import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart' hide Text;

import '../../core/api/api_client.dart';
import '../../core/models.dart';
import '../../core/theme/app_theme.dart';
import '../../core/widgets/common.dart';

// ------------------------------------------------------------------ helpers
String _d(dynamic v) => fmtDate(asDate(v));

String _t(dynamic v) {
  final s = (v ?? '').toString();
  return s.length >= 5 ? s.substring(0, 5) : s;
}

String _dayLabel(dynamic v) {
  final d = asDate(v);
  if (d == null) return '—';
  return '${dayFr[dayOrder[d.weekday - 1]] ?? ''} ${fmtDate(d)}';
}

String _slot(JMap t) => str(t['startTime']) == null ? 'Toute la journée' : '${_t(t['startTime'])} - ${_t(t['endTime'])}';

String? _blankToNull(String s) => s.trim().isEmpty ? null : s.trim();

/// Rethrows API errors as already-explained strings, so form sheets show them as is.
Future<T> _guard<T>(Future<T> Function() f, String Function(ApiException) explain) async {
  try {
    return await f();
  } on ApiException catch (e) {
    throw explain(e);
  }
}

// ================================================================== TASKS
const _taskStatus = <String, (String, Color)>{
  'ASSIGNED': ('À faire', EduColors.orange),
  'IN_PROGRESS': ('En cours', EduColors.sky),
  'DONE': ('Terminée', EduColors.emerald),
  'CANCELLED': ('Annulée', EduColors.slate500),
};

Widget _taskBadge(String? s) {
  final e = _taskStatus[s] ?? (s ?? '', EduColors.slate500);
  return Badge2(e.$1, color: e.$2);
}

String _explainTask(ApiException e) {
  final m = e.message;
  if (e.status == 429) return 'Trop de demandes : patientez un instant.';
  if (e.status == 403) return "Vous n'avez pas la permission de gérer les tâches.";
  if (m.contains('is not free')) return 'Professeur non disponible : ${m.split('is not free:').last.trim()}';
  if (m.contains('Only permanent')) return 'Seuls les professeurs permanents peuvent recevoir des tâches.';
  if (m.contains('in the past')) return 'La date est passée.';
  if (m.contains('both the start')) return "Renseignez l'heure de début et de fin, ou aucune des deux.";
  if (m.contains('end time')) return "L'heure de fin doit être après l'heure de début.";
  return m;
}

// ----------------------------------------------------------- professor side
class ProfessorTasksPage extends StatefulWidget {
  const ProfessorTasksPage({super.key});
  @override
  State<ProfessorTasksPage> createState() => _ProfessorTasksPageState();
}

class _ProfessorTasksPageState extends State<ProfessorTasksPage> {
  Key k = UniqueKey();

  Future<void> _start(JMap t) async {
    try {
      await _guard(() => apiOf(context).post('/api/professor/tasks/${t['id']}/start'), _explainTask);
      if (mounted) setState(() => k = UniqueKey());
    } catch (e) {
      if (mounted) toast(context, e.toString(), error: true);
    }
  }

  Future<void> _complete(JMap t) async {
    final api = apiOf(context);
    final note = TextEditingController();
    final ok = await showFormSheet(
      context,
      title: 'Marquer comme terminée',
      action: 'Terminer la tâche',
      fields: (_) => [
        Text(str(t['title']) ?? '', style: const TextStyle(fontWeight: FontWeight.w700)),
        const SizedBox(height: 10),
        Field(note, "Note pour l'administration (facultatif)", maxLines: 3),
      ],
      submit: () => _guard(() => api.post('/api/professor/tasks/${t['id']}/complete', body: {'note': _blankToNull(note.text)}), _explainTask),
    );
    if (ok == true && mounted) {
      toast(context, "Tâche terminée : l'administration est prévenue.");
      setState(() => k = UniqueKey());
    }
  }

  @override
  Widget build(BuildContext context) {
    final api = apiOf(context);
    return AsyncBody<List<JMap>>(
      key: k,
      load: () async => maps(await api.get('/api/professor/tasks')),
      builder: (context, rows, reload) {
        final open = rows.where((t) => t['status'] == 'ASSIGNED' || t['status'] == 'IN_PROGRESS').toList();
        final past = rows.where((t) => t['status'] == 'DONE' || t['status'] == 'CANCELLED').toList();
        Widget card(JMap t) => Panel(
              child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                Row(children: [
                  Expanded(child: Text(str(t['title']) ?? '', style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 16))),
                  _taskBadge(str(t['status'])),
                ]),
                const SizedBox(height: 4),
                Text('${_dayLabel(t['date'])} · ${_slot(t)}', style: const TextStyle(color: EduColors.slate500)),
                if ((str(t['description']) ?? '').isNotEmpty) Padding(padding: const EdgeInsets.only(top: 6), child: Text(str(t['description'])!)),
                if ((str(t['createdBy']) ?? '').isNotEmpty)
                  Padding(padding: const EdgeInsets.only(top: 6), child: Text('Attribuée par : ${t['createdBy']}', style: const TextStyle(fontSize: 12, color: EduColors.slate500))),
                if ((str(t['professorNote']) ?? '').isNotEmpty)
                  Padding(padding: const EdgeInsets.only(top: 6), child: Text('Votre note : ${t['professorNote']}')),
                if ((str(t['cancelReason']) ?? '').isNotEmpty)
                  Padding(padding: const EdgeInsets.only(top: 6), child: Text("Motif d'annulation : ${t['cancelReason']}", style: const TextStyle(color: EduColors.slate500))),
                if (t['status'] == 'ASSIGNED' || t['status'] == 'IN_PROGRESS')
                  Padding(
                    padding: const EdgeInsets.only(top: 10),
                    child: Wrap(spacing: 8, runSpacing: 8, children: [
                      if (t['status'] == 'ASSIGNED') OutlinedButton(onPressed: () => _start(t), child: const Text('Commencer')),
                      FilledButton(onPressed: () => _complete(t), child: const Text('Marquer comme terminée')),
                    ]),
                  ),
              ]),
            );
        return PageList([
          if (open.isEmpty) const EmptyState('Aucune tâche en cours.', icon: Icons.assignment_turned_in_outlined),
          for (final t in open) card(t),
          if (past.isNotEmpty) const Text('Terminées et annulées', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
          for (final t in past) card(t),
        ]);
      },
    );
  }
}

// -------------------------------------------------------------- agent side
class AdminTasksPage extends StatefulWidget {
  const AdminTasksPage({super.key});
  @override
  State<AdminTasksPage> createState() => _AdminTasksPageState();
}

class _AdminTasksPageState extends State<AdminTasksPage> {
  Key k = UniqueKey();
  String filter = '';

  Future<void> _new() async {
    final api = apiOf(context);
    final ok = await Navigator.push<bool>(context, MaterialPageRoute(builder: (_) => _NewTaskPage(api: api)));
    if (ok == true && mounted) {
      toast(context, 'Tâche attribuée : les professeurs sont prévenus.');
      setState(() => k = UniqueKey());
    }
  }

  Future<void> _cancel(JMap t) async {
    final api = apiOf(context);
    final reason = TextEditingController();
    final ok = await showFormSheet(
      context,
      title: 'Annuler la tâche',
      action: 'Annuler la tâche',
      fields: (_) => [
        Text(str(t['title']) ?? '', style: const TextStyle(fontWeight: FontWeight.w700)),
        const SizedBox(height: 10),
        Field(reason, "Motif d'annulation (facultatif)", maxLines: 2),
      ],
      submit: () => _guard(() => api.post('/api/admin/tasks/${t['id']}/cancel', body: {'reason': _blankToNull(reason.text)}), _explainTask),
    );
    if (ok == true && mounted) setState(() => k = UniqueKey());
  }

  @override
  Widget build(BuildContext context) {
    final api = apiOf(context);
    return Column(children: [
      Padding(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          FilledButton.icon(onPressed: _new, icon: const Icon(Icons.add), label: const Text('Nouvelle tâche')),
          const SizedBox(height: 12),
          Dropdown<String>(
            label: 'Statut',
            value: filter,
            items: const [
              DropdownMenuItem(value: '', child: Text('Toutes les tâches')),
              DropdownMenuItem(value: 'ASSIGNED', child: Text('À faire')),
              DropdownMenuItem(value: 'IN_PROGRESS', child: Text('En cours')),
              DropdownMenuItem(value: 'DONE', child: Text('Terminées')),
              DropdownMenuItem(value: 'CANCELLED', child: Text('Annulées')),
            ],
            onChanged: (v) => setState(() {
              filter = v ?? '';
              k = UniqueKey();
            }),
          ),
        ]),
      ),
      Expanded(
        child: AsyncBody<List<JMap>>(
          key: k,
          load: () async => maps(await api.get('/api/admin/tasks', query: {if (filter.isNotEmpty) 'status': filter})),
          builder: (context, rows, reload) => PageList([
            if (rows.isEmpty) const EmptyState('Aucune tâche.', icon: Icons.assignment_outlined),
            for (final t in rows)
              Panel(
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Row(children: [
                    Expanded(child: Text(str(t['title']) ?? '', style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 16))),
                    _taskBadge(str(t['status'])),
                  ]),
                  const SizedBox(height: 4),
                  Text('${str(t['professorName']) ?? ''} · ${_dayLabel(t['date'])} · ${_slot(t)}', style: const TextStyle(color: EduColors.slate500)),
                  if ((str(t['description']) ?? '').isNotEmpty) Padding(padding: const EdgeInsets.only(top: 6), child: Text(str(t['description'])!)),
                  if ((str(t['professorNote']) ?? '').isNotEmpty)
                    Padding(padding: const EdgeInsets.only(top: 6), child: Text('Note du professeur : ${t['professorNote']}')),
                  if ((str(t['cancelReason']) ?? '').isNotEmpty)
                    Padding(padding: const EdgeInsets.only(top: 6), child: Text("Motif d'annulation : ${t['cancelReason']}", style: const TextStyle(color: EduColors.slate500))),
                  if (t['status'] == 'ASSIGNED' || t['status'] == 'IN_PROGRESS')
                    Align(
                      alignment: AlignmentDirectional.centerStart,
                      child: TextButton(
                        onPressed: () => _cancel(t),
                        style: TextButton.styleFrom(foregroundColor: EduColors.red),
                        child: const Text('Annuler la tâche'),
                      ),
                    ),
                ]),
              ),
          ]),
        ),
      ),
    ]);
  }
}

class _NewTaskPage extends StatefulWidget {
  final ApiClient api;
  const _NewTaskPage({required this.api});
  @override
  State<_NewTaskPage> createState() => _NewTaskPageState();
}

class _NewTaskPageState extends State<_NewTaskPage> {
  final title = TextEditingController();
  final description = TextEditingController();
  DateTime? date;
  TimeOfDay? start;
  TimeOfDay? end;
  List<JMap> avail = [];
  final picked = <int>{};
  bool loadingAvail = false;
  bool busy = false;
  String? error;
  int _seq = 0;

  @override
  void dispose() {
    title.dispose();
    description.dispose();
    super.dispose();
  }

  bool get _slotValid {
    if (date == null) return false;
    if ((start == null) != (end == null)) return false;
    if (start != null && end != null) {
      final s = start!.hour * 60 + start!.minute;
      final e = end!.hour * 60 + end!.minute;
      if (e <= s) return false;
    }
    return true;
  }

  Future<void> _loadAvail() async {
    final seq = ++_seq;
    setState(() {
      picked.clear();
      avail = [];
      error = null;
    });
    if (!_slotValid) {
      if (date != null && ((start == null) != (end == null))) {
        setState(() => error = "Renseignez l'heure de début et de fin, ou aucune des deux.");
      } else if (date != null && start != null && end != null) {
        setState(() => error = "L'heure de fin doit être après l'heure de début.");
      }
      return;
    }
    setState(() => loadingAvail = true);
    try {
      final r = maps(await widget.api.get('/api/admin/tasks/available', query: {
        'date': isoDate(date!),
        if (start != null) 'start': hhmmOf(start!),
        if (end != null) 'end': hhmmOf(end!),
      }));
      if (!mounted || seq != _seq) return;
      setState(() {
        avail = r;
        loadingAvail = false;
      });
    } on ApiException catch (e) {
      if (!mounted || seq != _seq) return;
      setState(() {
        error = _explainTask(e);
        loadingAvail = false;
      });
    } catch (e) {
      if (!mounted || seq != _seq) return;
      setState(() {
        error = e.toString();
        loadingAvail = false;
      });
    }
  }

  Future<void> _pickDate() async {
    final now = DateTime.now();
    final d = await pickDate(context, initial: date ?? now, first: DateTime(now.year, now.month, now.day), last: now.add(const Duration(days: 365)));
    if (d == null) return;
    date = d;
    _loadAvail();
  }

  Future<void> _pickStart() async {
    final t = await pickTime(context, initial: start ?? const TimeOfDay(hour: 9, minute: 0));
    if (t == null) return;
    start = t;
    _loadAvail();
  }

  Future<void> _pickEnd() async {
    final t = await pickTime(context, initial: end ?? const TimeOfDay(hour: 11, minute: 0));
    if (t == null) return;
    end = t;
    _loadAvail();
  }

  Future<void> _submit() async {
    if (title.text.trim().isEmpty) {
      setState(() => error = 'Le titre est obligatoire.');
      return;
    }
    setState(() {
      busy = true;
      error = null;
    });
    try {
      await _guard(
        () => widget.api.post('/api/admin/tasks', body: {
          'title': title.text.trim(),
          'description': _blankToNull(description.text),
          'date': isoDate(date!),
          'startTime': start == null ? null : hhmmOf(start!),
          'endTime': end == null ? null : hhmmOf(end!),
          'professorIds': picked.toList(),
        }),
        _explainTask,
      );
      if (mounted) Navigator.pop(context, true);
    } catch (e) {
      if (mounted) {
        setState(() {
          busy = false;
          error = e.toString();
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final canSubmit = !busy && date != null && picked.isNotEmpty && title.text.trim().isNotEmpty && _slotValid;
    return Scaffold(
      appBar: AppBar(title: const Text('Nouvelle tâche')),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 40),
        children: [
          Panel(
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              TextField(
                controller: title,
                maxLength: 200,
                onChanged: (_) => setState(() {}),
                decoration: InputDecoration(labelText: tr('Titre')),
              ),
              const SizedBox(height: 8),
              Field(description, 'Description', maxLines: 3),
              OutlinedButton.icon(onPressed: busy ? null : _pickDate, icon: const Icon(Icons.event), label: Text(date == null ? 'Date' : isoDate(date!))),
              const SizedBox(height: 10),
              Row(children: [
                Expanded(
                  child: OutlinedButton.icon(
                    onPressed: busy ? null : _pickStart,
                    icon: const Icon(Icons.schedule),
                    label: Text(start == null ? 'Début (facultatif)' : 'Début : ${hhmmOf(start!).substring(0, 5)}'),
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: OutlinedButton.icon(
                    onPressed: busy ? null : _pickEnd,
                    icon: const Icon(Icons.schedule),
                    label: Text(end == null ? 'Fin (facultatif)' : 'Fin : ${hhmmOf(end!).substring(0, 5)}'),
                  ),
                ),
              ]),
              if (start != null || end != null)
                Align(
                  alignment: AlignmentDirectional.centerStart,
                  child: TextButton(
                    onPressed: busy
                        ? null
                        : () {
                            start = null;
                            end = null;
                            _loadAvail();
                          },
                    child: const Text('Toute la journée'),
                  ),
                ),
            ]),
          ),
          const SizedBox(height: 12),
          Panel(
            title: start != null ? 'Professeurs permanents libres sur ce créneau' : 'Professeurs permanents',
            child: loadingAvail
                ? const Padding(padding: EdgeInsets.all(12), child: Center(child: CircularProgressIndicator()))
                : avail.isEmpty
                    ? Text(date == null ? 'Choisissez une date.' : 'Aucun professeur permanent.', style: const TextStyle(color: EduColors.slate500))
                    : Column(children: [
                        for (final p in avail)
                          CheckboxListTile(
                            contentPadding: EdgeInsets.zero,
                            controlAffinity: ListTileControlAffinity.leading,
                            value: picked.contains(asInt(p['id'])),
                            onChanged: (p['free'] == true && !busy)
                                ? (v) => setState(() {
                                      final id = asInt(p['id'])!;
                                      v == true ? picked.add(id) : picked.remove(id);
                                    })
                                : null,
                            title: Text(str(p['name']) ?? ''),
                            subtitle: p['free'] == true ? null : Text('Occupé : ${p['reason'] ?? ''}'),
                          ),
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
                : Text('Attribuer la tâche : ${picked.length}'),
          ),
        ],
      ),
    );
  }
}

// ====================================================== TEACHER AI ASSISTANT
class TeacherAssistantPage extends StatefulWidget {
  const TeacherAssistantPage({super.key});
  @override
  State<TeacherAssistantPage> createState() => _TeacherAssistantPageState();
}

class _TeacherAssistantPageState extends State<TeacherAssistantPage> {
  static const suggestions = [
    'Quel est mon emploi du temps cette semaine ?',
    'Quels étudiants ont au moins 3 absences dans mes matières ?',
    'Quelle est la moyenne de mes étudiants par matière ?',
    "Quelles surveillances d'examens ai-je à venir ?",
    'Ai-je des tâches à faire ?',
    'Quels étudiants sont éliminés ?',
  ];

  final input = TextEditingController();
  final scroll = ScrollController();
  final messages = <({String role, String content})>[];
  bool busy = false;
  String? error;

  @override
  void dispose() {
    input.dispose();
    scroll.dispose();
    super.dispose();
  }

  String _explain(Object e) {
    if (e is ApiException) {
      if (e.status == 503) return "Le service d'IA est momentanément indisponible. Réessayez dans un instant.";
      if (e.status == 429) return 'Trop de questions : patientez quelques secondes.';
      return e.message;
    }
    return e.toString();
  }

  void _scrollDown() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (scroll.hasClients) {
        scroll.animateTo(scroll.position.maxScrollExtent, duration: const Duration(milliseconds: 200), curve: Curves.easeOut);
      }
    });
  }

  Future<void> _ask(String text) async {
    final q = text.trim();
    if (q.isEmpty || busy) return;
    final api = apiOf(context);
    final history = messages.length > 6 ? messages.sublist(messages.length - 6) : List.of(messages);
    setState(() {
      error = null;
      messages.add((role: 'user', content: q));
      input.clear();
      busy = true;
    });
    _scrollDown();
    try {
      final r = await api.post('/api/professor/assistant/ask', body: {
        'question': q,
        'history': [for (final m in history) {'role': m.role, 'content': m.content}],
      });
      final answer = str((r as Map)['answer']) ?? '';
      if (mounted) setState(() => messages.add((role: 'assistant', content: answer)));
    } catch (e) {
      if (mounted) setState(() => error = _explain(e));
    } finally {
      if (mounted) setState(() => busy = false);
      _scrollDown();
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Column(children: [
      Expanded(
        child: ListView(
          controller: scroll,
          padding: const EdgeInsets.all(16),
          children: [
            if (messages.isEmpty) ...[
              const Text(
                "Posez vos questions sur votre emploi du temps, vos classes, vos étudiants (absences, notes), vos examens et vos tâches. L'assistant ne lit que vos données et ne modifie rien.",
                style: TextStyle(color: EduColors.slate500),
              ),
              const SizedBox(height: 14),
              const Text('Par exemple :', style: TextStyle(fontWeight: FontWeight.w700)),
              const SizedBox(height: 8),
              Wrap(spacing: 8, runSpacing: 8, children: [
                for (final s in suggestions) ActionChip(label: Text(s), onPressed: () => _ask(tr(s))),
              ]),
            ],
            for (final m in messages)
              Align(
                alignment: m.role == 'user' ? AlignmentDirectional.centerEnd : AlignmentDirectional.centerStart,
                child: Container(
                  margin: const EdgeInsets.symmetric(vertical: 5),
                  padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
                  constraints: BoxConstraints(maxWidth: MediaQuery.of(context).size.width * 0.85),
                  decoration: BoxDecoration(
                    color: m.role == 'user' ? EduColors.primary : scheme.surfaceContainerHighest,
                    borderRadius: BorderRadius.circular(16),
                  ),
                  // Free text from the user / the AI: not run through the UI dictionary.
                  child: SelectableText(m.content, style: TextStyle(color: m.role == 'user' ? Colors.white : null)),
                ),
              ),
            if (busy)
              const Padding(
                padding: EdgeInsets.symmetric(vertical: 10),
                child: Row(children: [
                  SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2)),
                  SizedBox(width: 10),
                  Text("L'assistant consulte vos données…"),
                ]),
              ),
            if (error != null) Padding(padding: const EdgeInsets.only(top: 8), child: Text(error!, style: const TextStyle(color: EduColors.red, fontWeight: FontWeight.w600))),
          ],
        ),
      ),
      SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(12, 6, 12, 10),
          child: Row(crossAxisAlignment: CrossAxisAlignment.end, children: [
            if (messages.isNotEmpty)
              IconButton(
                tooltip: tr('Nouvelle conversation'),
                onPressed: busy ? null : () => setState(() {
                      messages.clear();
                      error = null;
                    }),
                icon: const Icon(Icons.add_comment_outlined),
              ),
            Expanded(
              child: TextField(
                controller: input,
                minLines: 1,
                maxLines: 4,
                maxLength: 1500,
                textInputAction: TextInputAction.send,
                onSubmitted: _ask,
                decoration: InputDecoration(hintText: tr('Votre question…'), counterText: ''),
              ),
            ),
            const SizedBox(width: 6),
            IconButton.filled(onPressed: busy ? null : () => _ask(input.text), icon: const Icon(Icons.send)),
          ]),
        ),
      ),
    ]);
  }
}

// ================================================ INTERNSHIP DOCUMENTS
const _docStatus = <String, (String, Color)>{
  'SUBMITTED': ('En attente de vérification', EduColors.orange),
  'ACCEPTED': ('Accepté', EduColors.emerald),
  'REJECTED': ('Refusé : à renvoyer', EduColors.red),
};

Widget _docBadge(String? s) {
  final e = _docStatus[s] ?? (s ?? '', EduColors.slate500);
  return Badge2(e.$1, color: e.$2);
}

class _DocKind {
  final String kind;
  final String label;
  final String hint;
  final List<String> extensions;
  final int maxBytes;
  final String maxLabel;
  const _DocKind(this.kind, this.label, this.hint, this.extensions, this.maxBytes, this.maxLabel);
}

const _kinds = [
  _DocKind('ATTESTATION', 'Attestation de stage', "Signée et tamponnée par l'entreprise : PDF, PNG ou JPG, 10 Mo maximum.", ['pdf', 'png', 'jpg', 'jpeg'], 10 * 1024 * 1024, '10 Mo'),
  _DocKind('REPORT', 'Rapport de stage', 'Version finale du rapport : PDF, 25 Mo maximum.', ['pdf'], 25 * 1024 * 1024, '25 Mo'),
];

String _mime(String name) {
  final n = name.toLowerCase();
  if (n.endsWith('.pdf')) return 'application/pdf';
  if (n.endsWith('.png')) return 'image/png';
  return 'image/jpeg';
}

String _explainDoc(ApiException e) {
  final m = e.message;
  if (e.status == 429) return 'Trop de demandes : patientez un instant.';
  if (e.status == 400) {
    return m.contains('report') ? 'Le rapport doit être un PDF valide de 25 Mo maximum.' : "L'attestation doit être un PDF, PNG ou JPG valide de 10 Mo maximum.";
  }
  if (e.status == 403) return "Vous n'avez pas la permission de gérer les stages.";
  if (e.status == 409) {
    if (m.contains('finished')) return 'Vous pourrez déposer ces documents une fois votre stage terminé.';
    if (m.contains('already processed')) return 'Ce document a déjà été traité.';
    return 'Ce document a déjà été accepté.';
  }
  return m;
}

// ------------------------------------------------------------ student side
class StudentInternshipDocsPage extends StatefulWidget {
  const StudentInternshipDocsPage({super.key});
  @override
  State<StudentInternshipDocsPage> createState() => _StudentInternshipDocsPageState();
}

class _StudentInternshipDocsPageState extends State<StudentInternshipDocsPage> {
  Key k = UniqueKey();
  String? busyKey;

  Future<void> _upload(int internshipId, _DocKind kind) async {
    final api = apiOf(context);
    final r = await FilePicker.platform.pickFiles(type: FileType.custom, allowedExtensions: kind.extensions, withData: true);
    final f = r?.files.single;
    if (f == null) return;
    if (f.bytes == null) {
      if (mounted) toast(context, 'Lecture du fichier impossible.', error: true);
      return;
    }
    if (f.size > kind.maxBytes) {
      if (mounted) toast(context, 'Fichier trop volumineux : ${kind.maxLabel} maximum.', error: true);
      return;
    }
    setState(() => busyKey = '$internshipId-${kind.kind}');
    try {
      await _guard(
        () => api.multipart('/api/student/internships/$internshipId/documents',
            fields: {'kind': kind.kind}, files: [UploadFile('file', f.name, f.bytes!, contentType: _mime(f.name))]),
        _explainDoc,
      );
      if (mounted) {
        toast(context, 'Document envoyé : un agent va le vérifier.');
        setState(() => k = UniqueKey());
      }
    } catch (e) {
      if (mounted) toast(context, e.toString(), error: true);
    } finally {
      if (mounted) setState(() => busyKey = null);
    }
  }

  @override
  Widget build(BuildContext context) {
    final api = apiOf(context);
    return AsyncBody<List<JMap>>(
      key: k,
      load: () async => maps(await api.get('/api/student/internship-documents')),
      builder: (context, items, reload) => PageList([
        const Text(
          "Une fois votre stage terminé, déposez votre attestation de stage et votre rapport de stage. Un agent de l'administration les vérifie.",
          style: TextStyle(color: EduColors.slate500),
        ),
        if (items.isEmpty) const EmptyState('Aucun stage enregistré pour le moment.', icon: Icons.work_outline),
        for (final i in items) _internshipPanel(i),
      ]),
    );
  }

  Widget _internshipPanel(JMap i) {
    final docs = maps(i['documents']);
    final finished = i['finished'] == true;
    final id = asInt(i['internshipId'])!;
    final sub = [
      if ((str(i['company']) ?? '').isNotEmpty) str(i['company'])!,
      '${_d(i['startDate'])} - ${_d(i['endDate'])}',
    ].join(' · ');
    return Panel(
      title: str(i['title']) ?? '',
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        Text(sub, style: const TextStyle(color: EduColors.slate500)),
        if (!finished)
          Padding(
            padding: const EdgeInsets.only(top: 10),
            child: Text('Ce stage n\'est pas encore terminé : vous pourrez déposer vos documents à partir du : ${_d(i['endDate'])}', style: const TextStyle(color: EduColors.slate500)),
          ),
        for (final kind in _kinds) _kindBlock(id, finished, kind, docs.where((d) => d['kind'] == kind.kind).firstOrNull),
      ]),
    );
  }

  Widget _kindBlock(int internshipId, bool finished, _DocKind kind, JMap? d) {
    final key = '$internshipId-${kind.kind}';
    final status = str(d?['status']);
    final note = str(d?['reviewNote']) ?? '';
    return Container(
      margin: const EdgeInsets.only(top: 12),
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(border: Border.all(color: EduColors.slate200), borderRadius: BorderRadius.circular(12)),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Text(kind.label, style: const TextStyle(fontWeight: FontWeight.w800)),
        const SizedBox(height: 2),
        Text(kind.hint, style: const TextStyle(fontSize: 12, color: EduColors.slate500)),
        const SizedBox(height: 8),
        if (d == null)
          const Text('Pas encore déposé.', style: TextStyle(color: EduColors.slate500))
        else ...[
          _docBadge(status),
          const SizedBox(height: 4),
          Text(str(d['fileName']) ?? '', maxLines: 1, overflow: TextOverflow.ellipsis, style: const TextStyle(fontSize: 12, color: EduColors.slate500)),
          if (note.isNotEmpty) Padding(padding: const EdgeInsets.only(top: 4), child: Text('${status == 'REJECTED' ? 'Motif' : 'Note'} : $note')),
        ],
        Wrap(spacing: 8, children: [
          if (d != null)
            TextButton.icon(
              onPressed: () => openProtectedFile(context, '/api/student/internship-documents/${d['id']}/file', name: str(d['fileName']) ?? 'document'),
              icon: const Icon(Icons.open_in_new, size: 18),
              label: const Text('Ouvrir'),
            ),
          if (finished && status != 'ACCEPTED')
            (d == null ? FilledButton(onPressed: busyKey == key ? null : () => _upload(internshipId, kind), child: Text(busyKey == key ? 'Envoi…' : 'Déposer le document'))
                : OutlinedButton(onPressed: busyKey == key ? null : () => _upload(internshipId, kind), child: Text(busyKey == key ? 'Envoi…' : 'Remplacer'))),
        ]),
      ]),
    );
  }
}

// -------------------------------------------------------------- agent side
class AdminInternshipDocsPage extends StatefulWidget {
  const AdminInternshipDocsPage({super.key});
  @override
  State<AdminInternshipDocsPage> createState() => _AdminInternshipDocsPageState();
}

class _AdminInternshipDocsPageState extends State<AdminInternshipDocsPage> {
  Key k = UniqueKey();
  String filter = 'SUBMITTED';

  Future<void> _decide(JMap r, bool accept) async {
    final api = apiOf(context);
    final text = TextEditingController();
    final ok = await showFormSheet(
      context,
      title: accept ? 'Accepter le document' : 'Refuser le document',
      action: accept ? 'Accepter' : 'Refuser',
      fields: (_) => [Field(text, accept ? "Note pour l'étudiant (facultatif)" : "Motif du refus (visible par l'étudiant)", maxLines: 3)],
      submit: () async {
        if (!accept && text.text.trim().isEmpty) throw 'Le motif est obligatoire.';
        await _guard(
          () => api.post('/api/admin/internship-documents/${r['id']}/${accept ? 'accept' : 'reject'}',
              body: accept ? {'note': _blankToNull(text.text)} : {'reason': text.text.trim()}),
          _explainDoc,
        );
      },
    );
    if (ok == true && mounted) setState(() => k = UniqueKey());
  }

  @override
  Widget build(BuildContext context) {
    final api = apiOf(context);
    return Column(children: [
      Padding(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
        child: Dropdown<String>(
          label: 'Statut',
          value: filter,
          items: const [
            DropdownMenuItem(value: 'SUBMITTED', child: Text('À vérifier')),
            DropdownMenuItem(value: 'ACCEPTED', child: Text('Acceptés')),
            DropdownMenuItem(value: 'REJECTED', child: Text('Refusés')),
            DropdownMenuItem(value: '', child: Text('Tous')),
          ],
          onChanged: (v) => setState(() {
            filter = v ?? '';
            k = UniqueKey();
          }),
        ),
      ),
      Expanded(
        child: AsyncBody<List<JMap>>(
          key: k,
          load: () async => maps(await api.get('/api/admin/internship-documents', query: {if (filter.isNotEmpty) 'status': filter})),
          builder: (context, rows, reload) => PageList([
            if (rows.isEmpty) const EmptyState('Aucun document.', icon: Icons.folder_open_outlined),
            for (final r in rows) _row(r),
          ]),
        ),
      ),
    ]);
  }

  Widget _row(JMap r) {
    final reviewedBy = str(r['reviewedBy']);
    final note = str(r['reviewNote']) ?? '';
    final company = str(r['company']) ?? '';
    return Panel(
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          Expanded(
            child: Text(
              '${r['kind'] == 'REPORT' ? 'Rapport de stage' : 'Attestation de stage'}',
              style: const TextStyle(fontWeight: FontWeight.w800),
            ),
          ),
          _docBadge(str(r['status'])),
        ]),
        const SizedBox(height: 2),
        Text('${str(r['studentName']) ?? ''} (${str(r['studentNumber']) ?? ''})', style: const TextStyle(fontWeight: FontWeight.w600)),
        Text('${str(r['internshipTitle']) ?? ''}${company.isNotEmpty ? ' · $company' : ''}', style: const TextStyle(color: EduColors.slate500)),
        Text('${fmtDateTime(asDate(r['submittedAt']))} · ${str(r['fileName']) ?? ''}', style: const TextStyle(fontSize: 12, color: EduColors.slate500)),
        if (reviewedBy != null) Padding(padding: const EdgeInsets.only(top: 6), child: Text('Décision de $reviewedBy${note.isNotEmpty ? ' : $note' : ''}')),
        const SizedBox(height: 6),
        Wrap(spacing: 8, runSpacing: 4, children: [
          OutlinedButton.icon(
            onPressed: () => openProtectedFile(context, '/api/admin/internship-documents/${r['id']}/file', name: str(r['fileName']) ?? 'document'),
            icon: const Icon(Icons.open_in_new, size: 18),
            label: const Text('Ouvrir le fichier'),
          ),
          if (r['status'] == 'SUBMITTED') ...[
            FilledButton(onPressed: () => _decide(r, true), child: const Text('Accepter')),
            OutlinedButton(
              onPressed: () => _decide(r, false),
              style: OutlinedButton.styleFrom(foregroundColor: EduColors.red),
              child: const Text('Refuser'),
            ),
          ],
        ]),
      ]),
    );
  }
}
