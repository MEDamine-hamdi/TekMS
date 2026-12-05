import 'package:flutter/material.dart' hide Text;

import '../../core/api/api_client.dart';
import '../../core/models.dart';
import '../../core/theme/app_theme.dart';
import '../../core/widgets/common.dart';
import 'academic_shared.dart';

Widget _muted(BuildContext context, String text, {double size = 12}) =>
    Text(text, style: TextStyle(fontSize: size, color: Theme.of(context).hintColor));

// ================================================================ results
/// "Mes résultats" (path = /api/student/results) and "Résultats annuels" (/api/student/annual).
class _StudentYearsPage extends StatelessWidget {
  final String path;
  final String intro;
  final String empty;
  const _StudentYearsPage({required this.path, required this.intro, required this.empty});

  @override
  Widget build(BuildContext context) {
    final api = apiOf(context);
    return AsyncBody<List<JMap>>(
      key: ValueKey(path),
      load: () async => maps(await api.get(path)),
      builder: (context, years, reload) => PageList([
        _muted(context, intro, size: 13),
        if (years.isEmpty) EmptyState(empty, icon: Icons.school_outlined),
        for (final y in years) _year(context, y),
      ]),
    );
  }

  Widget _year(BuildContext context, JMap y) {
    final annual = y['annual'] is Map ? Map<String, dynamic>.from(y['annual'] as Map) : null;
    final s1 = y['s1'] is Map ? Map<String, dynamic>.from(y['s1'] as Map) : null;
    final s2 = y['s2'] is Map ? Map<String, dynamic>.from(y['s2'] as Map) : null;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Text('${str(y['className']) ?? ''} · ${str(y['academicYear']) ?? ''}', style: const TextStyle(fontSize: 18, fontWeight: FontWeight.w800)),
      const SizedBox(height: 8),
      if (annual != null)
        Panel(
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Wrap(crossAxisAlignment: WrapCrossAlignment.center, spacing: 10, runSpacing: 4, children: [
              const Text('Moyenne annuelle', style: TextStyle(fontWeight: FontWeight.w700)),
              Text('${num2(annual['average'])} / 20', style: const TextStyle(fontSize: 22, fontWeight: FontWeight.w900)),
              verdictBadge(str(annual['status'])),
              Text('Crédits : ${annual['creditsObtained']} / ${annual['creditsTotal']}'),
            ]),
            if ((str(annual['reason']) ?? '').isNotEmpty) Padding(padding: const EdgeInsets.only(top: 6), child: Text(str(annual['reason'])!)),
            if ((str(annual['formula']) ?? '').isNotEmpty) Padding(padding: const EdgeInsets.only(top: 4), child: _muted(context, str(annual['formula'])!)),
          ]),
        ),
      if (s1 != null) ...[
        const Padding(padding: EdgeInsets.only(top: 8, bottom: 6), child: Text('Semestre 1', style: TextStyle(fontWeight: FontWeight.w800))),
        ResultBreakdownView(result: s1),
      ],
      if (s2 != null) ...[
        const Padding(padding: EdgeInsets.only(top: 8, bottom: 6), child: Text('Semestre 2', style: TextStyle(fontWeight: FontWeight.w800))),
        ResultBreakdownView(result: s2),
      ],
      const SizedBox(height: 12),
    ]);
  }
}

class StudentResultsPage extends StatelessWidget {
  const StudentResultsPage({super.key});
  @override
  Widget build(BuildContext context) => const _StudentYearsPage(
        path: '/api/student/results',
        intro: 'Vos moyennes publiées, avec le détail du calcul : évaluations, matières, paniers, semestres et année.',
        empty: "Aucun résultat publié pour le moment. Vous serez prévenu(e) dès que l'administration publiera vos résultats.",
      );
}

class StudentAnnualPage extends StatelessWidget {
  const StudentAnnualPage({super.key});
  @override
  Widget build(BuildContext context) => const _StudentYearsPage(
        path: '/api/student/annual',
        intro: "Votre moyenne annuelle et sa validation, publiées par l'administration après délibération. Elles tiennent compte du rattrapage.",
        empty: 'Aucun résultat annuel publié pour le moment.',
      );
}

// ================================================================ retakes
const _sessionStatus = <String, (String, Color)>{
  'DRAFT': ('Brouillon', EduColors.slate500),
  'SCHEDULED': ('Calendrier publié', EduColors.sky),
  'COMPLETED': ('Clôturée', EduColors.violet),
  'PENDING_DELIBERATION': ('En délibération', EduColors.orange),
  'APPROVED': ('Approuvée', EduColors.indigo),
  'PUBLISHED': ('Résultats publiés', EduColors.emerald),
};

class StudentAcademicRetakesPage extends StatelessWidget {
  const StudentAcademicRetakesPage({super.key});

  @override
  Widget build(BuildContext context) {
    final api = apiOf(context);
    return AsyncBody<JMap>(
      load: () async {
        final r = await api.get('/api/student/retake-sessions');
        // The certificate make-up exams used to answer on the same path with a list: ignore that shape.
        return r is Map ? Map<String, dynamic>.from(r) : <String, dynamic>{};
      },
      builder: (context, data, reload) {
        final eligible = maps(data['eligible']);
        final sessions = maps(data['sessions']);
        return PageList([
          _muted(context, "Les matières que vous devez repasser, les dates de l'examen de rattrapage et vos résultats mis à jour après publication.", size: 13),
          if (eligible.isEmpty && sessions.isEmpty) const EmptyState("Vous n'avez aucun rattrapage à passer.", icon: Icons.event_repeat_outlined),
          if (eligible.isNotEmpty) const Text('Matières à repasser', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
          for (final g in eligible)
            Panel(
              title: '${str(g['className']) ?? ''} · ${str(g['academicYear']) ?? ''} · ${semesterLabel(str(g['semester']))}',
              child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                for (final s in maps(g['subjects']))
                  Padding(
                    padding: const EdgeInsets.symmetric(vertical: 2),
                    child: Text('${str(s['subject']) ?? ''} (moyenne ${num2(s['average'])} · ${str(s['basket']) ?? ''})'),
                  ),
                const SizedBox(height: 6),
                _muted(context, "Les dates seront communiquées par l'administration."),
              ]),
            ),
          for (final s in sessions) _session(context, s),
        ]);
      },
    );
  }

  Widget _session(BuildContext context, JMap s) {
    final status = str(s['status']);
    final st = _sessionStatus[status] ?? (status ?? '', EduColors.slate500);
    final updated = s['updated'] is Map ? Map<String, dynamic>.from(s['updated'] as Map) : null;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Row(children: [
        Expanded(child: Text(str(s['name']) ?? '', style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w800))),
        Badge2(st.$1, color: st.$2),
      ]),
      const SizedBox(height: 6),
      for (final x in maps(s['subjects']))
        Panel(
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text(str(x['subject']) ?? '', style: const TextStyle(fontWeight: FontWeight.w800)),
            Text(str(x['date']) == null
                ? 'Date à venir'
                : '${dayOf(x['date'])} · ${hm(x['startTime'])}-${hm(x['endTime'])}${(str(x['room']) ?? '').isNotEmpty ? ' · salle ${x['room']}' : ''}'),
            if (status == 'PUBLISHED')
              Padding(
                padding: const EdgeInsets.only(top: 4),
                child: Text(x['participation'] == 'ABSENT'
                    ? "Absent au rattrapage : votre note d'origine est conservée."
                    : "Note d'origine ${num2(x['originalGrade'])} · rattrapage ${num2(x['retakeGrade'])} · note retenue ${num2(x['finalGrade'])}"),
              ),
          ]),
        ),
      if (status == 'PUBLISHED' && updated != null) ...[
        Text('Moyenne du semestre : ${num2(s['previousAverage'])} avant le rattrapage, ${num2(s['updatedAverage'])} après.', style: const TextStyle(fontWeight: FontWeight.w700)),
        const SizedBox(height: 8),
        ResultBreakdownView(result: updated),
      ],
      const SizedBox(height: 12),
    ]);
  }
}

// ============================================================ transcripts
class StudentTranscriptsPage extends StatelessWidget {
  const StudentTranscriptsPage({super.key});

  static String _slug(String s) {
    final t = s.toLowerCase().replaceAll(RegExp(r'[^a-z0-9]+'), '-').replaceAll(RegExp(r'^-+|-+$'), '');
    return t.isEmpty ? 'document' : t;
  }

  @override
  Widget build(BuildContext context) {
    final api = apiOf(context);
    return AsyncBody<List<JMap>>(
      load: () async => maps(await api.get('/api/student/transcript-classes')),
      builder: (context, options, reload) => PageList([
        _muted(context, "Votre relevé de notes officiel en PDF, avec les moyennes, les crédits et les validations publiés par l'administration.", size: 13),
        if (options.isEmpty) const EmptyState("Aucun relevé disponible pour le moment : il apparaît dès que vos résultats sont publiés.", icon: Icons.description_outlined),
        for (final o in options)
          Panel(
            child: Row(children: [
              Expanded(
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Text(str(o['className']) ?? '', style: const TextStyle(fontWeight: FontWeight.w800)),
                  _muted(context, 'Année universitaire ${str(o['academicYear']) ?? ''}'),
                ]),
              ),
              FilledButton.icon(
                onPressed: () => openProtectedFile(context, '/api/student/transcript?classId=${o['classId']}', name: 'releve-notes-${_slug(str(o['academicYear']) ?? '')}.pdf'),
                icon: const Icon(Icons.picture_as_pdf_outlined, size: 18),
                label: const Text('Relevé (PDF)'),
              ),
            ]),
          ),
      ]),
    );
  }
}

// ============================================================ history
class StudentAcademicHistoryPage extends StatelessWidget {
  const StudentAcademicHistoryPage({super.key});

  @override
  Widget build(BuildContext context) {
    final api = apiOf(context);
    return AsyncBody<JMap>(
      load: () async => Map<String, dynamic>.from(await api.get('/api/student/history') as Map),
      builder: (context, view, reload) => PageList([
        _muted(context, 'Tous vos résultats publiés, année après année : semestres (avec le rattrapage quand il y en a eu), moyenne annuelle et crédits.', size: 13),
        AcademicHistoryList(years: maps(view['years'])),
        _muted(context, "Le détail du calcul est dans « Mes résultats » et « Résultats annuels ». Votre relevé officiel se télécharge dans « Relevés de notes »."),
      ]),
    );
  }
}

// ============================================================ progression
const _decision = <String, (String, Color)>{
  'PROMOTED': ('Admis(e) en année supérieure', EduColors.emerald),
  'CONDITIONAL': ('Admis(e) conditionnellement', EduColors.sky),
  'REPEAT': ('Redoublement', EduColors.red),
  'PENDING': ('En attente de délibération', EduColors.orange),
};

class StudentProgressionPage extends StatelessWidget {
  const StudentProgressionPage({super.key});

  @override
  Widget build(BuildContext context) {
    final api = apiOf(context);
    return AsyncBody<List<JMap>>(
      load: () async => maps(await api.get('/api/student/progression')),
      builder: (context, items, reload) => PageList([
        _muted(context, "La décision de passage prise après la délibération annuelle, publiée par l'administration.", size: 13),
        if (items.isEmpty) const EmptyState('Aucune décision publiée pour le moment. Vous serez prévenu(e) dès sa publication.', icon: Icons.trending_up_outlined),
        for (final p in items)
          Panel(
            title: '${str(p['className']) ?? ''} · ${str(p['academicYear']) ?? ''}',
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Builder(builder: (_) {
                final d = _decision[str(p['decision'])] ?? (str(p['decision']) ?? '', EduColors.slate500);
                return Badge2(d.$1, color: d.$2);
              }),
              const SizedBox(height: 8),
              Text('Moyenne annuelle : ${num2(p['annualAverage'])} · Crédits : ${p['credits']}/${p['creditsTotal']}${(asInt(p['missingCredits']) ?? 0) > 0 ? ' (${p['missingCredits']} manquant(s))' : ''}'),
              const SizedBox(height: 6),
              if (p['byJury'] == true)
                _muted(context, 'Cette décision a été prise par le jury de délibération.', size: 13)
              else if ((str(p['explanation']) ?? '').isNotEmpty)
                _muted(context, str(p['explanation'])!, size: 13),
            ]),
          ),
      ]),
    );
  }
}

// ============================================================ complaints
const kComplaintStatus = <String, (String, Color)>{
  'OPEN': ('Déposée', EduColors.orange),
  'IN_REVIEW': ("En cours d'examen", EduColors.sky),
  'ACCEPTED': ('Acceptée', EduColors.emerald),
  'REJECTED': ('Refusée', EduColors.red),
  'WITHDRAWN': ('Retirée', EduColors.slate500),
};
const kEventLabel = <String, String>{
  'SUBMITTED': 'Réclamation déposée',
  'TAKEN': 'Prise en charge',
  'COMMENT': 'Message',
  'ACCEPTED': 'Acceptée',
  'REJECTED': 'Refusée',
  'WITHDRAWN': 'Retirée',
};

Widget complaintBadge(String? s) {
  final e = kComplaintStatus[s] ?? (s ?? '', EduColors.slate500);
  return Badge2(e.$1, color: e.$2);
}

bool complaintActive(String? s) => s == 'OPEN' || s == 'IN_REVIEW';

String explainComplaint(Object e) {
  if (e is! ApiException) return e.toString();
  final m = e.message;
  if (e.status == 403) return 'Action non autorisée.';
  if (m.contains('period for these results is over')) return 'Le délai de réclamation pour ces résultats est dépassé.';
  if (m.contains('complaints in progress')) return 'Vous avez déjà le nombre maximal de réclamations en cours : attendez qu\'une soit traitée.';
  if (m.contains('already in progress')) return 'Une réclamation sur ce résultat est déjà en cours.';
  if (m.contains('not part of your result')) return 'Cette matière ne fait pas partie de votre résultat.';
  if (m.contains('not published')) return 'Ces résultats ne sont pas publiés.';
  if (m.contains('cannot be changed this way')) return 'Cette réclamation est déjà clôturée.';
  if (m.contains('not your')) return 'Cette réclamation ne vous appartient pas.';
  if (e.status == 400) return 'Vérifiez les champs : le message doit contenir au moins 10 caractères.';
  return m;
}

class StudentComplaintsPage extends StatefulWidget {
  const StudentComplaintsPage({super.key});
  @override
  State<StudentComplaintsPage> createState() => _StudentComplaintsPageState();
}

class _StudentComplaintsPageState extends State<StudentComplaintsPage> {
  Key k = UniqueKey();

  Future<void> _new(List<JMap> targets) async {
    final api = apiOf(context);
    JMap? target;
    int? subjectId;
    final message = TextEditingController();
    final ok = await showFormSheet(
      context,
      title: 'Déposer une réclamation',
      action: 'Envoyer la réclamation',
      fields: (set) => [
        Dropdown<JMap>(
          label: 'Résultats concernés',
          value: target,
          items: [
            for (final t in targets)
              DropdownMenuItem(value: t, child: Text('${str(t['className']) ?? ''} · ${str(t['academicYear']) ?? ''} · ${semesterLabel(str(t['semester']))}')),
          ],
          onChanged: (v) => set(() {
            target = v;
            subjectId = null;
          }),
        ),
        if (target != null)
          Dropdown<int?>(
            label: 'Matière (facultatif)',
            value: subjectId,
            items: [
              const DropdownMenuItem<int?>(value: null, child: Text('Tout le résultat du semestre')),
              for (final s in maps(target!['subjects'])) DropdownMenuItem<int?>(value: asInt(s['id']), child: Text(str(s['name']) ?? '')),
            ],
            onChanged: (v) => set(() => subjectId = v),
          ),
        if (target != null && target!['open'] != true)
          Padding(padding: const EdgeInsets.only(bottom: 8), child: Text(str(target!['closedReason']) ?? '', style: const TextStyle(color: EduColors.orange))),
        Field(message, 'Votre message (10 caractères minimum)', maxLines: 4),
      ],
      submit: () async {
        if (target == null) throw 'Choisissez les résultats concernés.';
        if (target!['open'] != true) throw str(target!['closedReason']) ?? 'Réclamation impossible.';
        if (message.text.trim().length < 10) throw 'Le message doit contenir au moins 10 caractères.';
        try {
          await api.post('/api/student/complaints', body: {
            'classId': target!['classId'],
            'semester': target!['semester'],
            'subjectId': subjectId,
            'message': message.text.trim(),
          });
        } catch (e) {
          throw explainComplaint(e);
        }
      },
    );
    if (ok == true && mounted) {
      toast(context, "Réclamation envoyée : l'administration va l'examiner et vous serez prévenu(e) de la décision.");
      setState(() => k = UniqueKey());
    }
  }

  Future<void> _open(int id) async {
    await Navigator.push(context, MaterialPageRoute(builder: (_) => _ComplaintDetailPage(id: id)));
    if (mounted) setState(() => k = UniqueKey());
  }

  @override
  Widget build(BuildContext context) {
    final api = apiOf(context);
    return AsyncBody<(List<JMap>, List<JMap>)>(
      key: k,
      load: () async {
        final t = maps(await api.get('/api/student/complaints/targets'));
        final r = maps(await api.get('/api/student/complaints'));
        return (t, r);
      },
      builder: (context, data, reload) {
        final targets = data.$1;
        final rows = data.$2;
        return PageList([
          _muted(context, "Si vous pensez qu'une note ou une moyenne publiée est erronée, déposez une réclamation. L'administration l'examine et vous répond ici.", size: 13),
          if (targets.isEmpty)
            _muted(context, "Vous pourrez réclamer dès que vos résultats d'un semestre seront publiés.", size: 13)
          else
            FilledButton.icon(onPressed: () => _new(targets), icon: const Icon(Icons.add), label: const Text('Déposer une réclamation')),
          const Text('Mes réclamations', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
          if (rows.isEmpty) const EmptyState('Aucune réclamation.', icon: Icons.rate_review_outlined),
          for (final r in rows)
            ListTileCard(
              onTap: () => _open(asInt(r['id'])!),
              title: Text('${str(r['className']) ?? ''} · ${semesterLabel(str(r['semester']))}${(str(r['subjectName']) ?? '').isNotEmpty ? ' · ${r['subjectName']}' : ''}', style: const TextStyle(fontWeight: FontWeight.w700)),
              subtitle: Text('Déposée le ${stampOf(r['createdAt'])}${asDouble(r['snapshotAverage']) != null ? ' · moyenne contestée ${num2(r['snapshotAverage'])}' : ''}'),
              trailing: complaintBadge(str(r['status'])),
            ),
        ]);
      },
    );
  }
}

class _ComplaintDetailPage extends StatefulWidget {
  final int id;
  const _ComplaintDetailPage({required this.id});
  @override
  State<_ComplaintDetailPage> createState() => _ComplaintDetailPageState();
}

class _ComplaintDetailPageState extends State<_ComplaintDetailPage> {
  JMap? detail;
  Object? error;
  bool loading = true;
  final reply = TextEditingController();

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    reply.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    try {
      final d = Map<String, dynamic>.from(await apiOf(context).get('/api/student/complaints/${widget.id}') as Map);
      if (mounted) setState(() { detail = d; loading = false; error = null; });
    } catch (e) {
      if (mounted) setState(() { loading = false; error = e; });
    }
  }

  Future<void> _act(String path, [Map<String, dynamic>? body]) async {
    try {
      final r = await apiOf(context).post('/api/student/complaints/${widget.id}/$path', body: body);
      if (mounted) setState(() { detail = Map<String, dynamic>.from(r as Map); reply.clear(); });
    } catch (e) {
      if (mounted) toast(context, explainComplaint(e), error: true);
    }
  }

  @override
  Widget build(BuildContext context) {
    final d = detail;
    return Scaffold(
      appBar: AppBar(title: const Text('Réclamation')),
      body: loading
          ? const Center(child: CircularProgressIndicator())
          : d == null
              ? ErrorState(error ?? 'Erreur', () { setState(() => loading = true); _load(); })
              : _body(context, d),
    );
  }

  Widget _body(BuildContext context, JMap d) {
    final row = Map<String, dynamic>.from(d['row'] as Map);
    final status = str(row['status']);
    final resolution = str(row['resolution']) ?? '';
    return PageList([
      Panel(
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text('${str(row['className']) ?? ''} · ${semesterLabel(str(row['semester']))}${(str(row['subjectName']) ?? '').isNotEmpty ? ' · ${row['subjectName']}' : ''}', style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 16)),
          const SizedBox(height: 6),
          complaintBadge(status),
          if (resolution.isNotEmpty) Padding(padding: const EdgeInsets.only(top: 8), child: Text('Décision de ${row['resolvedBy']} : $resolution')),
        ]),
      ),
      for (final ev in maps(d['events']))
        Panel(
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('${kEventLabel[str(ev['action'])] ?? str(ev['action']) ?? ''} · ${str(ev['actor']) ?? ''}', style: const TextStyle(fontWeight: FontWeight.w700)),
            _muted(context, stampOf(ev['at'])),
            if ((str(ev['message']) ?? '').isNotEmpty) Padding(padding: const EdgeInsets.only(top: 4), child: SelectableText(str(ev['message'])!)),
          ]),
        ),
      if (complaintActive(status))
        Panel(
          child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Field(reply, 'Ajouter un message...', maxLines: 3),
            FilledButton(
              onPressed: () {
                if (reply.text.trim().isEmpty) return;
                _act('comment', {'message': reply.text.trim()});
              },
              child: const Text('Envoyer le message'),
            ),
            const SizedBox(height: 8),
            OutlinedButton(
              onPressed: () async {
                if (await confirmDialog(context, 'Retirer la réclamation', 'Retirer cette réclamation ?', danger: true, ok: 'Retirer')) _act('withdraw');
              },
              style: OutlinedButton.styleFrom(foregroundColor: EduColors.red),
              child: const Text('Retirer la réclamation'),
            ),
          ]),
        ),
    ]);
  }
}

// ============================================================ professor retakes
const _gradeStatus = <String, (String, Color)>{
  'EMPTY': ('Pas de note', EduColors.slate500),
  'DRAFT': ('Brouillon', EduColors.orange),
  'SUBMITTED': ('Soumise', EduColors.sky),
  'VALIDATED': ('Validée', EduColors.emerald),
};

String explainRetake(Object e) {
  if (e is! ApiException) return e.toString();
  final m = e.message;
  if (e.status == 403) return 'Action non autorisée.';
  if (e.status == 429) return 'Trop de demandes : patientez un instant.';
  if (m.contains('already submitted')) return "Cette note est déjà soumise : l'administration doit la renvoyer.";
  if (m.contains('not assigned')) return "Cet examen de rattrapage ne vous est pas attribué.";
  if (m.contains('between 0 and')) return 'La note doit être comprise entre 0 et le barème.';
  if (m.contains('not taken place')) return "L'examen n'a pas encore eu lieu.";
  if (m.contains('not possible while')) return "Cette action n'est pas possible à l'étape actuelle de la session.";
  return m;
}

class ProfessorRetakesPage extends StatefulWidget {
  const ProfessorRetakesPage({super.key});
  @override
  State<ProfessorRetakesPage> createState() => _ProfessorRetakesPageState();
}

class _ProfessorRetakesPageState extends State<ProfessorRetakesPage> {
  Key k = UniqueKey();
  final controllers = <int, TextEditingController>{};

  @override
  void dispose() {
    for (final c in controllers.values) {
      c.dispose();
    }
    super.dispose();
  }

  TextEditingController _ctl(JMap e) {
    final id = asInt(e['id'])!;
    return controllers.putIfAbsent(id, () => TextEditingController(text: asDouble(e['grade']) == null ? '' : '${e['grade']}'));
  }

  Future<void> _save(JMap e, bool absent) async {
    final raw = _ctl(e).text.replaceAll(',', '.').trim();
    if (!absent && (raw.isEmpty || double.tryParse(raw) == null)) {
      toast(context, 'Saisissez une note ou cochez absent.', error: true);
      return;
    }
    try {
      await apiOf(context).put('/api/professor/retakes/entries/${e['id']}', body: {'grade': absent ? null : double.parse(raw), 'absent': absent});
      if (mounted) {
        for (final c in controllers.values) {
          c.dispose();
        }
        controllers.clear();
        setState(() => k = UniqueKey());
      }
    } catch (err) {
      if (mounted) toast(context, explainRetake(err), error: true);
    }
  }

  Future<void> _submit(JMap s) async {
    if (!await confirmDialog(context, 'Soumettre les notes', 'Soumettre ces notes pour validation ? Vous ne pourrez plus les modifier sans l\'accord de l\'administration.', ok: 'Soumettre')) return;
    if (!mounted) return;
    try {
      await apiOf(context).post('/api/professor/retakes/slots/${s['slotId']}/submit');
      if (mounted) {
        toast(context, "Notes soumises : un agent de l'administration va les valider.");
        for (final c in controllers.values) {
          c.dispose();
        }
        controllers.clear();
        setState(() => k = UniqueKey());
      }
    } catch (err) {
      if (mounted) toast(context, explainRetake(err), error: true);
    }
  }

  @override
  Widget build(BuildContext context) {
    final api = apiOf(context);
    return AsyncBody<List<JMap>>(
      key: k,
      load: () async => maps(await api.get('/api/professor/retakes')),
      builder: (context, slots, reload) => PageList([
        _muted(context, "Les examens de rattrapage qui vous sont attribués : saisissez les notes à partir du jour de l'examen, puis soumettez-les à l'administration.", size: 13),
        if (slots.isEmpty) const EmptyState("Aucun examen de rattrapage ne vous est attribué pour le moment.", icon: Icons.event_repeat_outlined),
        for (final s in slots) _slot(context, s),
      ]),
    );
  }

  Widget _slot(BuildContext context, JMap s) {
    final editable = s['canEnter'] == true;
    final entries = maps(s['entries']);
    final st = _sessionStatus[str(s['sessionStatus'])] ?? (str(s['sessionStatus']) ?? '', EduColors.slate500);
    final pending = entries.where((e) => e['gradeStatus'] == 'DRAFT' || (e['gradeStatus'] == 'EMPTY' && e['participation'] == 'ABSENT')).length;
    return Panel(
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(str(s['subjectName']) ?? '', style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
              Text('${str(s['className']) ?? ''} · ${semesterLabel(str(s['semester']))} · ${str(s['sessionName']) ?? ''}'),
              Text('${dayOf(s['date'])} · ${hm(s['startTime'])}-${hm(s['endTime'])}${(str(s['room']) ?? '').isNotEmpty ? ' · salle ${s['room']}' : ''}'),
            ]),
          ),
          Badge2(st.$1, color: st.$2),
        ]),
        if (!editable && s['sessionStatus'] == 'SCHEDULED') Padding(padding: const EdgeInsets.only(top: 8), child: _muted(context, "La saisie des notes ouvre le jour de l'examen.", size: 13)),
        const Divider(height: 20),
        for (final e in entries) _entry(context, e, editable),
        if (editable)
          Padding(
            padding: const EdgeInsets.only(top: 8),
            child: FilledButton(
              onPressed: entries.isEmpty ? null : () => _submit(s),
              child: Text('Soumettre les notes pour validation${pending > 0 ? ' : $pending' : ''}'),
            ),
          ),
      ]),
    );
  }

  Widget _entry(BuildContext context, JMap e, bool editable) {
    final status = str(e['gradeStatus']);
    final locked = !editable || status == 'SUBMITTED' || status == 'VALIDATED';
    final gs = _gradeStatus[status] ?? (status ?? '', EduColors.slate500);
    final absent = e['participation'] == 'ABSENT';
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 6),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(str(e['studentName']) ?? '', style: const TextStyle(fontWeight: FontWeight.w700)),
              _muted(context, str(e['studentNumber']) ?? ''),
            ]),
          ),
          Badge2(gs.$1, color: gs.$2),
        ]),
        const SizedBox(height: 6),
        if (absent)
          const Text('Absent', style: TextStyle(color: EduColors.red, fontWeight: FontWeight.w800))
        else
          Row(children: [
            SizedBox(
              width: 100,
              child: TextField(
                controller: _ctl(e),
                enabled: !locked,
                keyboardType: const TextInputType.numberWithOptions(decimal: true),
                decoration: const InputDecoration(isDense: true, hintText: 'Note'),
              ),
            ),
            const SizedBox(width: 8),
            if (!locked) ...[
              OutlinedButton(onPressed: () => _save(e, false), child: const Text('Enregistrer')),
              const SizedBox(width: 6),
              TextButton(onPressed: () => _save(e, true), style: TextButton.styleFrom(foregroundColor: EduColors.red), child: const Text('Absent')),
            ],
          ]),
        if ((str(e['returnNote']) ?? '').isNotEmpty) Text('Renvoyée : ${e['returnNote']}', style: const TextStyle(fontSize: 12, color: EduColors.orange)),
      ]),
    );
  }
}
