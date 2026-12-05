import 'dart:async';

import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart' hide Text;

import '../../core/api/api_client.dart';
import '../../core/models.dart';
import '../../core/theme/app_theme.dart';
import '../../core/widgets/common.dart';

// ---------------------------------------------------------------- helpers
const _certStatus = <String, (String, Color)>{
  'PENDING': ('En attente de vérification', EduColors.orange),
  'APPROVED': ('Validé', EduColors.emerald),
  'REJECTED': ('Refusé', EduColors.red),
  'REVOKED': ('Validation annulée', EduColors.slate500),
  'WITHDRAWN': ('Retiré', EduColors.slate500),
};

const _retakeStatus = <String, (String, Color)>{
  'TO_SCHEDULE': ('À planifier', EduColors.orange),
  'SCHEDULED': ('Planifié', EduColors.sky),
  'DONE': ('Passé', EduColors.emerald),
  'CANCELLED': ('Annulé', EduColors.slate500),
};

Widget _certBadge(String? s) {
  final e = _certStatus[s] ?? (s ?? '', EduColors.slate500);
  return Badge2(e.$1, color: e.$2);
}

Widget _retakeBadge(String? s) {
  final e = _retakeStatus[s] ?? (s ?? '', EduColors.slate500);
  return Badge2(e.$1, color: e.$2);
}

String _d(dynamic v) => fmtDate(asDate(v));

String _period(dynamic a, dynamic b) => str(a) == str(b) ? _d(a) : '${_d(a)} - ${_d(b)}';

String _t(dynamic v) {
  final s = (v ?? '').toString();
  return s.length >= 5 ? s.substring(0, 5) : s;
}

/// Same wording as the web helper `explain`.
String explainCert(Object e) {
  if (e is! ApiException) return e.toString();
  final m = e.message;
  if (e.status == 429) return 'Trop de demandes : patientez un instant.';
  if (m.contains('deadline')) {
    return "Le délai pour envoyer ce certificat par l'application est dépassé : remettez-le à l'administration.";
  }
  if (m.contains('already covers')) return 'Un certificat couvre déjà ces dates.';
  if (m.contains('3 certificates')) return 'Vous avez déjà 3 certificats en attente de vérification.';
  if (m.contains('must be a PDF')) return 'Le certificat doit être un PDF, PNG ou JPG de 5 Mo maximum.';
  if (m.contains('file is required')) return 'Joignez le fichier du certificat.';
  if (m.contains('No absence or exam')) return 'Aucune absence ni aucun examen dans cette période.';
  if (m.contains('at most 60 days')) return 'Un certificat couvre 60 jours au maximum.';
  if (m.contains('too old')) return 'Cette période est trop ancienne.';
  if (m.contains('Invalid period')) return 'Période invalide.';
  if (m.contains('already used') || m.contains('room')) return 'Salle déjà utilisée à ce moment.';
  if (m.contains('has an exam')) return 'Un étudiant a déjà un examen à ce moment.';
  if (m.contains('make-up exam at this time')) return 'Un étudiant a déjà un rattrapage à ce moment.';
  if (e.status == 403) return 'Action non autorisée.';
  return e.toString();
}

/// Runs [f] and rethrows API errors with the explained (French) message.
Future<T> _guard<T>(Future<T> Function() f) async {
  try {
    return await f();
  } on ApiException catch (e) {
    throw explainCert(e);
  }
}

String _mime(String name) {
  final n = name.toLowerCase();
  if (n.endsWith('.pdf')) return 'application/pdf';
  if (n.endsWith('.png')) return 'image/png';
  return 'image/jpeg';
}

Future<PlatformFile?> _pickCertificateFile(BuildContext context) async {
  final r = await FilePicker.platform.pickFiles(
    type: FileType.custom,
    allowedExtensions: const ['pdf', 'png', 'jpg', 'jpeg'],
    withData: true,
  );
  final f = r?.files.single;
  if (f == null) return null;
  if (f.bytes == null) {
    if (context.mounted) toast(context, 'Lecture du fichier impossible.', error: true);
    return null;
  }
  if (f.size > 5 * 1024 * 1024) {
    if (context.mounted) toast(context, 'Le certificat doit être un PDF, PNG ou JPG de 5 Mo maximum.', error: true);
    return null;
  }
  return f;
}

// ------------------------------------------------------------ shared form
/// Date range + coverage preview + exams to tick + note + file.
/// Used by the student (send a certificate) and the agent (in-person certificate).
class _CertificateFormPage extends StatefulWidget {
  final String title;
  final String intro;
  final String submitLabel;
  final bool fileRequired;
  final Future<dynamic> Function(String from, String to) coverageFor;
  final Future<void> Function(String from, String to, String note, List<int> examIds, PlatformFile? file) onSubmit;
  const _CertificateFormPage({
    super.key,
    required this.title,
    required this.intro,
    required this.submitLabel,
    required this.fileRequired,
    required this.coverageFor,
    required this.onSubmit,
  });
  @override
  State<_CertificateFormPage> createState() => _CertificateFormPageState();
}

class _CertificateFormPageState extends State<_CertificateFormPage> {
  DateTime? from;
  DateTime? to;
  final note = TextEditingController();
  PlatformFile? file;
  List<JMap> absences = [];
  List<JMap> exams = [];
  final picked = <int>{};
  bool loaded = false;
  bool loadingCov = false;
  bool busy = false;
  String? error;
  Timer? _debounce;
  int _seq = 0;

  @override
  void dispose() {
    _debounce?.cancel();
    note.dispose();
    super.dispose();
  }

  void _refreshCoverage() {
    _debounce?.cancel();
    setState(() {
      loaded = false;
      absences = [];
      exams = [];
      picked.clear();
      error = null;
    });
    final f = from, t = to;
    if (f == null || t == null || t.isBefore(f)) return;
    final seq = ++_seq;
    setState(() => loadingCov = true);
    _debounce = Timer(const Duration(milliseconds: 250), () async {
      try {
        final r = await widget.coverageFor(isoDate(f), isoDate(t));
        if (!mounted || seq != _seq) return;
        final m = Map<String, dynamic>.from(r as Map);
        setState(() {
          absences = maps(m['absences']);
          exams = maps(m['exams']);
          loaded = true;
          loadingCov = false;
        });
      } catch (e) {
        if (!mounted || seq != _seq) return;
        setState(() {
          error = explainCert(e);
          loadingCov = false;
        });
      }
    });
  }

  Future<void> _pickFrom() async {
    final now = DateTime.now();
    final d = await pickDate(context,
        initial: from ?? now, first: now.subtract(const Duration(days: 365)), last: now);
    if (d == null) return;
    from = d;
    if (to != null && to!.isBefore(d)) to = null;
    _refreshCoverage();
  }

  Future<void> _pickTo() async {
    final f = from;
    if (f == null) {
      toast(context, "Choisissez d'abord la date de début.", error: true);
      return;
    }
    final d = await pickDate(context,
        initial: to ?? f, first: f, last: f.add(const Duration(days: 59)));
    if (d == null) return;
    to = d;
    _refreshCoverage();
  }

  bool get _nothing => loaded && absences.isEmpty && exams.isEmpty;

  Future<void> _submit() async {
    final f = from, t = to;
    if (f == null || t == null) return;
    if (widget.fileRequired && file == null) {
      setState(() => error = 'Joignez le fichier du certificat.');
      return;
    }
    setState(() {
      busy = true;
      error = null;
    });
    try {
      await widget.onSubmit(isoDate(f), isoDate(t), note.text.trim(), picked.toList(), file);
      if (mounted) Navigator.pop(context, true);
    } catch (e) {
      if (mounted) {
        setState(() {
          busy = false;
          error = e is ApiException ? explainCert(e) : e.toString();
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final canSubmit = !busy && loaded && !_nothing && from != null && to != null;
    return Scaffold(
      appBar: AppBar(title: Text(widget.title)),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 40),
        children: [
          Panel(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(widget.intro, style: const TextStyle(color: EduColors.slate500)),
              const SizedBox(height: 14),
              Row(children: [
                Expanded(
                  child: OutlinedButton.icon(
                    onPressed: busy ? null : _pickFrom,
                    icon: const Icon(Icons.event),
                    label: Text(from == null ? 'Du' : isoDate(from!)),
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: OutlinedButton.icon(
                    onPressed: busy ? null : _pickTo,
                    icon: const Icon(Icons.event),
                    label: Text(to == null ? 'Au' : isoDate(to!)),
                  ),
                ),
              ]),
            ]),
          ),
          const SizedBox(height: 12),
          if (loadingCov) const Padding(padding: EdgeInsets.all(16), child: Center(child: CircularProgressIndicator())),
          if (loaded) ...[
            Panel(
              title: 'Absences en séance concernées : ${absences.length}',
              child: absences.isEmpty
                  ? const Text('Aucune.', style: TextStyle(color: EduColors.slate500))
                  : Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                      for (final a in absences) Padding(padding: const EdgeInsets.symmetric(vertical: 2), child: Text('${_d(a['date'])} · ${str(a['subjectName']) ?? ''}')),
                    ]),
            ),
            if (exams.isNotEmpty) ...[
              const SizedBox(height: 12),
              Panel(
                title: 'Examens manqués',
                child: Column(children: [
                  for (final x in exams)
                    CheckboxListTile(
                      contentPadding: EdgeInsets.zero,
                      controlAffinity: ListTileControlAffinity.leading,
                      value: picked.contains(asInt(x['examId'])),
                      onChanged: busy
                          ? null
                          : (v) => setState(() {
                                final id = asInt(x['examId'])!;
                                v == true ? picked.add(id) : picked.remove(id);
                              }),
                      title: Text('${str(x['subjectName']) ?? ''} (${str(x['examType']) ?? ''})'),
                      subtitle: Text('${_d(x['date'])} ${_t(x['startTime'])}'),
                    ),
                ]),
              ),
            ],
            if (_nothing) ...[
              const SizedBox(height: 12),
              const Panel(child: Text('Aucune absence ni aucun examen dans cette période.', style: TextStyle(color: EduColors.orange, fontWeight: FontWeight.w700))),
            ],
          ],
          const SizedBox(height: 12),
          Panel(
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Field(note, 'Commentaire (facultatif)', maxLines: 2),
              OutlinedButton.icon(
                onPressed: busy
                    ? null
                    : () async {
                        final f = await _pickCertificateFile(context);
                        if (f != null) setState(() => file = f);
                      },
                icon: const Icon(Icons.attach_file),
                label: Text(file == null
                    ? (widget.fileRequired ? 'Joindre le certificat (PDF, PNG, JPG)' : 'Joindre un scan (facultatif)')
                    : '${file!.name} · ${fmtSize(file!.size)}'),
              ),
              const SizedBox(height: 4),
              const Text('PDF, PNG ou JPG, 5 Mo maximum.', style: TextStyle(fontSize: 12, color: EduColors.slate500)),
            ]),
          ),
          if (error != null)
            Padding(
              padding: const EdgeInsets.only(top: 12),
              child: Text(error!, style: const TextStyle(color: EduColors.red, fontWeight: FontWeight.w600)),
            ),
          const SizedBox(height: 16),
          FilledButton(
            onPressed: canSubmit ? _submit : null,
            child: busy
                ? const SizedBox(width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white))
                : Text(widget.submitLabel),
          ),
        ],
      ),
    );
  }
}

Future<void> _submitCertificate(
  ApiClient api,
  String path,
  Map<String, String> fields,
  List<int> examIds,
  PlatformFile? file,
) {
  return _guard(() => api.multipart(
        path,
        fields: fields,
        repeated: {if (examIds.isNotEmpty) 'examIds': [for (final i in examIds) '$i']},
        files: file == null ? const [] : [UploadFile('file', file.name, file.bytes!, contentType: _mime(file.name))],
      ));
}

// ======================================================== Student page
class StudentCertificatesPage extends StatefulWidget {
  const StudentCertificatesPage({super.key});
  @override
  State<StudentCertificatesPage> createState() => _StudentCertificatesPageState();
}

class _StudentCertificatesPageState extends State<StudentCertificatesPage> {
  Key k = UniqueKey();

  Future<void> _new() async {
    final api = apiOf(context);
    final ok = await Navigator.push<bool>(
      context,
      MaterialPageRoute(
        builder: (_) => _CertificateFormPage(
          title: 'Envoyer un certificat',
          intro: "Indiquez la période couverte par votre certificat médical. Il est à envoyer dans les 7 jours qui suivent la fin de l'absence.",
          submitLabel: 'Envoyer le certificat',
          fileRequired: true,
          coverageFor: (from, to) => _guard(() => api.get('/api/student/certificates/coverage', query: {'from': from, 'to': to})),
          onSubmit: (from, to, note, examIds, file) => _submitCertificate(
            api,
            '/api/student/certificates',
            {'startDate': from, 'endDate': to, if (note.isNotEmpty) 'note': note},
            examIds,
            file,
          ),
        ),
      ),
    );
    if (ok == true && mounted) {
      toast(context, 'Certificat envoyé : il sera vérifié par l\'administration.');
      setState(() => k = UniqueKey());
    }
  }

  Future<void> _withdraw(JMap c, Future<void> Function() reload) async {
    final ok = await confirmDialog(context, 'Retirer ce certificat ?', 'Il ne sera plus examiné par l\'administration.', danger: true, ok: 'Retirer');
    if (!ok || !mounted) return;
    try {
      await _guard(() => apiOf(context).delete('/api/student/certificates/${c['id']}'));
      await reload();
    } catch (e) {
      if (mounted) toast(context, e.toString(), error: true);
    }
  }

  @override
  Widget build(BuildContext context) {
    final api = apiOf(context);
    return AsyncBody<(List<JMap>, List<JMap>)>(
      key: k,
      load: () async {
        final c = maps(await api.get('/api/student/certificates'));
        // Tolerant: the same path may also serve the academic retake sessions (a map, not a list).
        final rr = await api.get('/api/student/retakes');
        final r = rr is List ? maps(rr) : <JMap>[];
        return (c, r);
      },
      builder: (context, data, reload) {
        final certs = data.$1;
        final retakes = data.$2.where((r) => r['status'] != 'CANCELLED').toList();
        return PageList([
          FilledButton.icon(onPressed: _new, icon: const Icon(Icons.add), label: const Text('Envoyer un certificat')),
          Panel(
            title: 'Mes certificats',
            child: certs.isEmpty
                ? const Text('Aucun certificat envoyé.', style: TextStyle(color: EduColors.slate500))
                : Column(children: [
                    for (final c in certs) _StudentCertTile(c, onWithdraw: () => _withdraw(c, reload)),
                  ]),
          ),
          Panel(
            title: 'Mes rattrapages',
            child: retakes.isEmpty
                ? const Text('Aucun rattrapage.', style: TextStyle(color: EduColors.slate500))
                : Column(children: [for (final r in retakes) _StudentRetakeTile(r)]),
          ),
        ]);
      },
    );
  }
}

class _StudentCertTile extends StatelessWidget {
  final JMap c;
  final VoidCallback onWithdraw;
  const _StudentCertTile(this.c, {required this.onWithdraw});

  @override
  Widget build(BuildContext context) {
    final status = str(c['status']);
    final decidedBy = str(c['decidedBy']);
    final decisionNote = str(c['decisionNote']);
    final note = str(c['note']);
    final inPerson = str(c['source']) == 'IN_PERSON';
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 8),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          Expanded(child: Text(_period(c['startDate'], c['endDate']), style: const TextStyle(fontWeight: FontWeight.w800))),
          _certBadge(status),
        ]),
        const SizedBox(height: 2),
        Text(inPerson ? 'Remis en personne' : "Envoyé par l'application", style: const TextStyle(fontSize: 12, color: EduColors.slate500)),
        if (note != null && note.isNotEmpty) Padding(padding: const EdgeInsets.only(top: 4), child: Text(note)),
        if (decidedBy != null)
          Padding(
            padding: const EdgeInsets.only(top: 4),
            child: Text(
              status == 'REJECTED' && decisionNote != null && decisionNote.isNotEmpty
                  ? 'Motif du refus : $decisionNote'
                  : 'Décision de $decidedBy${decisionNote != null && decisionNote.isNotEmpty ? ' : $decisionNote' : ''}',
              style: TextStyle(fontSize: 13, color: status == 'REJECTED' ? EduColors.red : EduColors.slate500),
            ),
          ),
        const SizedBox(height: 4),
        Wrap(spacing: 8, children: [
          if (c['hasFile'] == true)
            TextButton.icon(
              onPressed: () => openProtectedFile(context, '/api/student/certificates/${c['id']}/file', name: str(c['fileName']) ?? 'certificat'),
              icon: const Icon(Icons.open_in_new, size: 18),
              label: const Text('Ouvrir le fichier'),
            ),
          if (status == 'PENDING')
            TextButton.icon(
              onPressed: onWithdraw,
              style: TextButton.styleFrom(foregroundColor: EduColors.red),
              icon: const Icon(Icons.undo, size: 18),
              label: const Text('Retirer'),
            ),
        ]),
        const Divider(height: 1),
      ]),
    );
  }
}

class _StudentRetakeTile extends StatelessWidget {
  final JMap r;
  const _StudentRetakeTile(this.r);

  @override
  Widget build(BuildContext context) {
    final date = str(r['date']);
    final room = str(r['room']);
    final when = date == null
        ? 'Date à venir : vous serez prévenu.'
        : '${_d(date)} ${_t(r['startTime'])}-${_t(r['endTime'])}${room != null && room.isNotEmpty ? ' · salle $room' : ''}';
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 8),
      child: Row(children: [
        Expanded(
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('${str(r['subjectName']) ?? ''} (${str(r['examType']) ?? ''})', style: const TextStyle(fontWeight: FontWeight.w700)),
            Text(when),
            Text('Examen manqué : ${_d(r['originalDate'])}', style: const TextStyle(fontSize: 12, color: EduColors.slate500)),
          ]),
        ),
        _retakeBadge(str(r['status'])),
      ]),
    );
  }
}

// ======================================================== Agent page
class AdminCertificatesPage extends StatefulWidget {
  const AdminCertificatesPage({super.key});
  @override
  State<AdminCertificatesPage> createState() => _AdminCertificatesPageState();
}

class _AdminCertificatesPageState extends State<AdminCertificatesPage> {
  int tab = 0; // 0 pending, 1 history, 2 retakes
  Key k = UniqueKey();
  final picked = <int>{};

  void _refresh() => setState(() => k = UniqueKey());

  Future<void> _openDetail(int id) async {
    final changed = await Navigator.push<bool>(
      context,
      MaterialPageRoute(builder: (_) => _CertificateDetailPage(id: id)),
    );
    if (changed == true) _refresh();
  }

  Future<void> _inPerson() async {
    final api = apiOf(context);
    final ok = await Navigator.push<bool>(context, MaterialPageRoute(builder: (_) => _InPersonPage(api: api)));
    if (ok == true && mounted) {
      toast(context, 'Certificat enregistré et validé.');
      _refresh();
    }
  }

  Future<void> _schedule() async {
    final api = apiOf(context);
    DateTime? date;
    TimeOfDay start = const TimeOfDay(hour: 9, minute: 0);
    TimeOfDay end = const TimeOfDay(hour: 11, minute: 0);
    final room = TextEditingController();
    final ok = await showFormSheet(
      context,
      title: 'Planifier le rattrapage',
      action: 'Planifier',
      fields: (set) => [
        OutlinedButton.icon(
          onPressed: () async {
            final d = await pickDate(context, initial: date ?? DateTime.now(), first: DateTime.now(), last: DateTime.now().add(const Duration(days: 365)));
            if (d != null) set(() => date = d);
          },
          icon: const Icon(Icons.event),
          label: Text(date == null ? 'Date' : isoDate(date!)),
        ),
        const SizedBox(height: 10),
        Row(children: [
          Expanded(
            child: OutlinedButton.icon(
              onPressed: () async {
                final t = await pickTime(context, initial: start);
                if (t != null) set(() => start = t);
              },
              icon: const Icon(Icons.schedule),
              label: Text('Début : ${hhmmOf(start).substring(0, 5)}'),
            ),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: OutlinedButton.icon(
              onPressed: () async {
                final t = await pickTime(context, initial: end);
                if (t != null) set(() => end = t);
              },
              icon: const Icon(Icons.schedule),
              label: Text('Fin : ${hhmmOf(end).substring(0, 5)}'),
            ),
          ),
        ]),
        const SizedBox(height: 12),
        Field(room, 'Salle'),
      ],
      submit: () async {
        if (date == null) throw 'Choisissez la date du rattrapage.';
        await _guard(() => api.post('/api/admin/retakes/schedule', body: {
              'retakeIds': picked.toList(),
              'date': isoDate(date!),
              'startTime': hhmmOf(start),
              'endTime': hhmmOf(end),
              'room': room.text.trim().isEmpty ? null : room.text.trim(),
            }));
      },
    );
    if (ok == true && mounted) {
      toast(context, 'Rattrapage planifié : les étudiants sont prévenus.');
      picked.clear();
      _refresh();
    }
  }

  Future<void> _simple(String path, {String? confirm}) async {
    if (confirm != null) {
      final ok = await confirmDialog(context, confirm, 'Cette action est définitive.', danger: true, ok: 'Annuler le rattrapage');
      if (!ok || !mounted) return;
    }
    try {
      await _guard(() => apiOf(context).post(path));
      _refresh();
    } catch (e) {
      if (mounted) toast(context, e.toString(), error: true);
    }
  }

  @override
  Widget build(BuildContext context) {
    final api = apiOf(context);
    return Column(children: [
      Padding(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
        child: Row(children: [
          Expanded(
            child: SegmentedButton<int>(
              showSelectedIcon: false,
              segments: const [
                ButtonSegment(value: 0, label: Text('À vérifier')),
                ButtonSegment(value: 1, label: Text('Historique')),
                ButtonSegment(value: 2, label: Text('Rattrapages')),
              ],
              selected: {tab},
              onSelectionChanged: (s) => setState(() => tab = s.first),
            ),
          ),
        ]),
      ),
      Expanded(
        child: AsyncBody<(List<JMap>, List<JMap>)>(
          key: k,
          load: () async {
            final c = maps(await api.get('/api/admin/certificates'));
            final r = maps(await api.get('/api/admin/retakes'));
            return (c, r);
          },
          builder: (context, data, reload) {
            final rows = data.$1;
            final retakes = data.$2;
            final pending = rows.where((r) => r['status'] == 'PENDING').toList();
            final toSchedule = retakes.where((r) => r['status'] == 'TO_SCHEDULE').toList();
            final scheduled = retakes.where((r) => r['status'] == 'SCHEDULED' || r['status'] == 'DONE').toList();
            picked.removeWhere((id) => !toSchedule.any((r) => asInt(r['id']) == id));

            Widget certList(List<JMap> items, String empty) => items.isEmpty
                ? EmptyState(empty, icon: Icons.medical_information_outlined)
                : Column(children: [
                    for (final c in items)
                      ListTileCard(
                        onTap: () => _openDetail(asInt(c['id'])!),
                        title: Text('${str(c['studentName']) ?? ''} (${str(c['studentNumber']) ?? ''})', style: const TextStyle(fontWeight: FontWeight.w800)),
                        subtitle: Text('${_period(c['startDate'], c['endDate'])}\n${str(c['source']) == 'IN_PERSON' ? 'Remis en personne' : "Envoyé par l'application"} · ${fmtDateTime(asDate(c['createdAt']))}'),
                        trailing: _certBadge(str(c['status'])),
                      ),
                  ]);

            return PageList([
              FilledButton.icon(onPressed: _inPerson, icon: const Icon(Icons.how_to_reg_outlined), label: const Text('Certificat remis en personne')),
              if (tab == 0) certList(pending, 'Aucun certificat à vérifier.'),
              if (tab == 1) certList(rows, 'Aucun certificat.'),
              if (tab == 2) ...[
                Panel(
                  title: 'À planifier : ${toSchedule.length}',
                  child: toSchedule.isEmpty
                      ? const Text('Aucun rattrapage à planifier.', style: TextStyle(color: EduColors.slate500))
                      : Column(children: [
                          for (final r in toSchedule)
                            CheckboxListTile(
                              contentPadding: EdgeInsets.zero,
                              controlAffinity: ListTileControlAffinity.leading,
                              value: picked.contains(asInt(r['id'])),
                              onChanged: (v) => setState(() {
                                final id = asInt(r['id'])!;
                                v == true ? picked.add(id) : picked.remove(id);
                              }),
                              title: Text('${str(r['studentName']) ?? ''} (${str(r['studentNumber']) ?? ''})'),
                              subtitle: Text('${str(r['subjectName']) ?? ''} (${str(r['examType']) ?? ''}), examen du ${_d(r['originalDate'])}'),
                            ),
                          if (picked.isNotEmpty)
                            SizedBox(
                              width: double.infinity,
                              child: FilledButton(onPressed: _schedule, child: Text('Planifier : ${picked.length}')),
                            ),
                        ]),
                ),
                Panel(
                  title: 'Planifiés et passés',
                  child: scheduled.isEmpty
                      ? const Text('Aucun.', style: TextStyle(color: EduColors.slate500))
                      : Column(children: [
                          for (final r in scheduled)
                            Padding(
                              padding: const EdgeInsets.symmetric(vertical: 8),
                              child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                                Row(children: [
                                  Expanded(child: Text('${str(r['studentName']) ?? ''} · ${str(r['subjectName']) ?? ''}', style: const TextStyle(fontWeight: FontWeight.w700))),
                                  _retakeBadge(str(r['status'])),
                                ]),
                                if (str(r['date']) != null)
                                  Text('${_d(r['date'])} ${_t(r['startTime'])}-${_t(r['endTime'])}${(str(r['room']) ?? '').isNotEmpty ? ' · salle ${r['room']}' : ''}'),
                                if (r['status'] == 'SCHEDULED')
                                  Wrap(spacing: 8, children: [
                                    TextButton(onPressed: () => _simple('/api/admin/retakes/${r['id']}/done'), child: const Text('Marquer passé')),
                                    TextButton(
                                      onPressed: () => _simple('/api/admin/retakes/${r['id']}/cancel', confirm: 'Annuler ce rattrapage ?'),
                                      style: TextButton.styleFrom(foregroundColor: EduColors.red),
                                      child: const Text('Annuler'),
                                    ),
                                  ]),
                                const Divider(height: 1),
                              ]),
                            ),
                        ]),
                ),
              ],
            ]);
          },
        ),
      ),
    ]);
  }
}

// ------------------------------------------------------- Agent detail
class _CertificateDetailPage extends StatefulWidget {
  final int id;
  const _CertificateDetailPage({required this.id});
  @override
  State<_CertificateDetailPage> createState() => _CertificateDetailPageState();
}

class _CertificateDetailPageState extends State<_CertificateDetailPage> {
  Key k = UniqueKey();
  bool changed = false;
  bool busy = false;

  Future<void> _act(String action, Map<String, dynamic> body) async {
    setState(() => busy = true);
    try {
      await _guard(() => apiOf(context).post('/api/admin/certificates/${widget.id}/$action', body: body));
      changed = true;
      if (mounted) setState(() => k = UniqueKey());
    } catch (e) {
      if (mounted) toast(context, e.toString(), error: true);
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> _reject() async {
    final reason = TextEditingController();
    final ok = await showFormSheet(
      context,
      title: 'Refuser le certificat',
      action: 'Refuser',
      fields: (_) => [Field(reason, "Motif du refus (visible par l'étudiant)", maxLines: 3)],
      submit: () async {
        if (reason.text.trim().isEmpty) throw 'Le motif est obligatoire.';
        await _guard(() => apiOf(context).post('/api/admin/certificates/${widget.id}/reject', body: {'reason': reason.text.trim()}));
      },
    );
    if (ok == true) {
      changed = true;
      if (mounted) setState(() => k = UniqueKey());
    }
  }

  Future<void> _revoke() async {
    final note = TextEditingController();
    final ok = await showFormSheet(
      context,
      title: 'Annuler la validation',
      action: 'Annuler la validation',
      fields: (_) => [Field(note, "Motif de l'annulation (facultatif)", maxLines: 3)],
      submit: () => _guard(() => apiOf(context).post('/api/admin/certificates/${widget.id}/revoke', body: {'note': note.text.trim().isEmpty ? null : note.text.trim()})),
    );
    if (ok == true) {
      changed = true;
      if (mounted) setState(() => k = UniqueKey());
    }
  }

  @override
  Widget build(BuildContext context) {
    final api = apiOf(context);
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) Navigator.pop(context, changed);
      },
      child: Scaffold(
        appBar: AppBar(title: const Text('Certificat médical')),
        body: AsyncBody<JMap>(
          key: k,
          load: () async => Map<String, dynamic>.from(await api.get('/api/admin/certificates/${widget.id}') as Map),
          builder: (context, d, reload) {
            final c = Map<String, dynamic>.from(d['row'] as Map);
            final absences = maps(d['absences']);
            final exams = maps(d['exams']);
            final retakes = maps(d['retakes']);
            final status = str(c['status']);
            final fileName = str(c['fileName']) ?? '';
            final isImage = c['hasFile'] == true && RegExp(r'\.(png|jpe?g)$', caseSensitive: false).hasMatch(fileName);
            final note = str(c['note']);
            final decidedBy = str(c['decidedBy']);
            final decisionNote = str(c['decisionNote']);
            return PageList([
              Panel(
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Text(str(c['studentName']) ?? '', style: const TextStyle(fontSize: 18, fontWeight: FontWeight.w800)),
                  Text('${str(c['studentNumber']) ?? ''} · ${_period(c['startDate'], c['endDate'])}', style: const TextStyle(color: EduColors.slate500)),
                  const SizedBox(height: 10),
                  Row(children: [
                    _certBadge(status),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Text(
                        '${str(c['source']) == 'IN_PERSON' ? 'Remis en personne' : "Envoyé par l'application"} · ${fmtDateTime(asDate(c['createdAt']))}',
                        style: const TextStyle(fontSize: 12, color: EduColors.slate500),
                      ),
                    ),
                  ]),
                  if (note != null && note.isNotEmpty) Padding(padding: const EdgeInsets.only(top: 10), child: Text(note)),
                  if (decidedBy != null)
                    Padding(
                      padding: const EdgeInsets.only(top: 10),
                      child: Text('Décision de $decidedBy${decisionNote != null && decisionNote.isNotEmpty ? ' : $decisionNote' : ''}'),
                    ),
                ]),
              ),
              Panel(
                title: 'Absences en séance : ${absences.length}',
                child: absences.isEmpty
                    ? const Text('Aucune.', style: TextStyle(color: EduColors.slate500))
                    : Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                        for (final a in absences) Padding(padding: const EdgeInsets.symmetric(vertical: 2), child: Text('${_d(a['date'])} · ${str(a['subjectName']) ?? ''}')),
                      ]),
              ),
              Panel(
                title: 'Examens manqués : ${exams.length}',
                child: exams.isEmpty
                    ? const Text('Aucun.', style: TextStyle(color: EduColors.slate500))
                    : Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                        for (final x in exams)
                          Padding(
                            padding: const EdgeInsets.symmetric(vertical: 2),
                            child: Text('${str(x['subjectName']) ?? ''} (${str(x['examType']) ?? ''}) · ${_d(x['date'])} ${_t(x['startTime'])}'),
                          ),
                      ]),
              ),
              if (c['hasFile'] == true)
                Panel(
                  title: 'Le certificat',
                  child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                    OutlinedButton.icon(
                      onPressed: () => openProtectedFile(context, '/api/admin/certificates/${widget.id}/file', name: fileName.isEmpty ? 'certificat' : fileName),
                      icon: const Icon(Icons.open_in_new),
                      label: const Text('Ouvrir le fichier'),
                    ),
                    if (isImage) _CertImage(path: '/api/admin/certificates/${widget.id}/file'),
                  ]),
                )
              else
                const Panel(child: Text("Aucun fichier joint (certificat papier remis à l'administration).", style: TextStyle(color: EduColors.slate500))),
              if (status == 'PENDING' || status == 'APPROVED')
                Panel(
                  child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                    if (status == 'PENDING') ...[
                      FilledButton(onPressed: busy ? null : () => _act('approve', {'note': null}), child: const Text('Valider le certificat')),
                      const SizedBox(height: 8),
                      OutlinedButton(
                        onPressed: busy ? null : _reject,
                        style: OutlinedButton.styleFrom(foregroundColor: EduColors.red),
                        child: const Text('Refuser'),
                      ),
                    ],
                    if (status == 'APPROVED')
                      OutlinedButton(
                        onPressed: busy ? null : _revoke,
                        style: OutlinedButton.styleFrom(foregroundColor: EduColors.red),
                        child: const Text('Annuler la validation'),
                      ),
                  ]),
                ),
              if (retakes.isNotEmpty)
                Panel(
                  title: 'Rattrapages créés',
                  child: Column(children: [
                    for (final r in retakes)
                      Padding(
                        padding: const EdgeInsets.symmetric(vertical: 4),
                        child: Row(children: [
                          Expanded(child: Text('${str(r['subjectName']) ?? ''} (${str(r['examType']) ?? ''})')),
                          _retakeBadge(str(r['status'])),
                        ]),
                      ),
                  ]),
                ),
            ]);
          },
        ),
      ),
    );
  }
}

class _CertImage extends StatelessWidget {
  final String path;
  const _CertImage({required this.path});
  @override
  Widget build(BuildContext context) {
    final api = apiOf(context);
    return Padding(
      padding: const EdgeInsets.only(top: 12),
      child: FutureBuilder(
        future: api.bytes(path),
        builder: (context, snap) {
          if (snap.connectionState != ConnectionState.done) {
            return const SizedBox(height: 80, child: Center(child: CircularProgressIndicator()));
          }
          if (snap.hasError || snap.data == null) return const SizedBox.shrink();
          return ClipRRect(
            borderRadius: BorderRadius.circular(12),
            child: Image.memory(snap.data!, fit: BoxFit.contain, errorBuilder: (_, __, ___) => const SizedBox.shrink()),
          );
        },
      ),
    );
  }
}

// ------------------------------------------------ Agent: in-person form
class _InPersonPage extends StatefulWidget {
  final ApiClient api;
  const _InPersonPage({required this.api});
  @override
  State<_InPersonPage> createState() => _InPersonPageState();
}

class _InPersonPageState extends State<_InPersonPage> {
  final q = TextEditingController();
  List<JMap> hits = [];
  JMap? student;
  Timer? _debounce;
  int _seq = 0;
  String? searchError;

  @override
  void initState() {
    super.initState();
    _search('');
  }

  @override
  void dispose() {
    _debounce?.cancel();
    q.dispose();
    super.dispose();
  }

  void _onQuery(String v) {
    _debounce?.cancel();
    _debounce = Timer(const Duration(milliseconds: 250), () => _search(v));
  }

  Future<void> _search(String v) async {
    final seq = ++_seq;
    try {
      final r = maps(await widget.api.get('/api/admin/certificates/students', query: {'q': v.trim()}));
      if (!mounted || seq != _seq) return;
      setState(() {
        hits = r;
        searchError = null;
      });
    } catch (e) {
      if (!mounted || seq != _seq) return;
      setState(() => searchError = explainCert(e));
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = student;
    if (s != null) {
      final sid = asInt(s['id']);
      // The form is rebuilt for each selected student (key) so its state starts clean.
      return _CertificateFormPage(
        key: ValueKey('student-$sid'),
        title: '${str(s['name']) ?? ''} (${str(s['number']) ?? ''})',
        intro: 'Vous avez vérifié le papier : il compte tout de suite. Les absences de la période sont supprimées et un rattrapage est créé pour chaque examen coché.',
        submitLabel: 'Enregistrer et valider',
        fileRequired: false,
        coverageFor: (from, to) => _guard(() => widget.api.get('/api/admin/certificates/coverage', query: {'studentId': '$sid', 'from': from, 'to': to})),
        onSubmit: (from, to, note, examIds, file) => _submitCertificate(
          widget.api,
          '/api/admin/certificates/in-person',
          {'studentId': '$sid', 'startDate': from, 'endDate': to, if (note.isNotEmpty) 'note': note},
          examIds,
          file,
        ),
      );
    }
    return Scaffold(
      appBar: AppBar(title: const Text('Certificat remis en personne')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          TextField(
            controller: q,
            onChanged: _onQuery,
            decoration: const InputDecoration(prefixIcon: Icon(Icons.search), labelText: 'Rechercher un étudiant (nom ou numéro)'),
          ),
          const SizedBox(height: 12),
          if (searchError != null) Text(searchError!, style: const TextStyle(color: EduColors.red)),
          if (hits.isEmpty && searchError == null) const EmptyState('Aucun étudiant trouvé.', icon: Icons.person_search_outlined),
          for (final h in hits)
            ListTileCard(
              onTap: () => setState(() => student = h),
              leading: Avatar(_initials(str(h['name']) ?? '?'), color: EduColors.primary),
              title: Text(str(h['name']) ?? '', style: const TextStyle(fontWeight: FontWeight.w700)),
              subtitle: Text(str(h['number']) ?? ''),
            ),
        ],
      ),
    );
  }
}

String _initials(String name) {
  final parts = name.trim().split(RegExp(r'\s+')).where((p) => p.isNotEmpty).toList();
  if (parts.isEmpty) return '?';
  if (parts.length == 1) return parts.first.substring(0, 1).toUpperCase();
  return (parts.first.substring(0, 1) + parts.last.substring(0, 1)).toUpperCase();
}
