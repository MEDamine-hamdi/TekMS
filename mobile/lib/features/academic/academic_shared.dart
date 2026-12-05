import 'package:flutter/material.dart' hide Text;

import '../../core/models.dart';
import '../../core/theme/app_theme.dart';
import '../../core/widgets/common.dart';

/// Number with 2 decimals, "-" when missing (same as the web helper `num`).
String num2(dynamic v, [int d = 2]) {
  final x = asDouble(v);
  return x == null ? '-' : x.toStringAsFixed(d);
}

String hm(dynamic t) {
  final s = (t ?? '').toString();
  return s.length >= 5 ? s.substring(0, 5) : s;
}

String semesterLabel(String? s) => s == 'S1' ? 'Semestre 1' : 'Semestre 2';

String stampOf(dynamic v) {
  final d = asDate(v);
  if (d == null) return '';
  return '${fmtDate(d)} ${d.hour.toString().padLeft(2, '0')}:${d.minute.toString().padLeft(2, '0')}';
}

String dayOf(dynamic v) {
  final d = asDate(v);
  if (d == null) return '-';
  return '${dayFr[dayOrder[d.weekday - 1]] ?? ''} ${fmtDate(d)}';
}

const kPhase = <String, (String, Color)>{
  'DRAFT': ('Brouillon', EduColors.slate500),
  'CALCULATED': ('Calculé', EduColors.sky),
  'PENDING_DELIBERATION': ('En délibération', EduColors.orange),
  'APPROVED': ('Approuvé', EduColors.violet),
  'PUBLISHED': ('Publié', EduColors.emerald),
};

const kVerdict = <String, (String, Color)>{
  'VALIDATED': ('Validé', EduColors.emerald),
  'NOT_VALIDATED': ('Non validé', EduColors.red),
  'PENDING': ('En attente', EduColors.orange),
  'COMPLETE': ('Complète', EduColors.emerald),
};

const kTypeLabel = <String, String>{'EXAM': 'Examen', 'QUIZ': 'Quiz', 'ASSIGNMENT': 'Devoir', 'PROJECT': 'Projet', 'PRACTICAL': 'TP'};

Widget verdictBadge(String? code) {
  final v = kVerdict[code] ?? (code ?? '', EduColors.slate500);
  return Badge2(v.$1, color: v.$2);
}

Widget phaseBadge(String? code) {
  final v = kPhase[code] ?? (code ?? '', EduColors.slate500);
  return Badge2(v.$1, color: v.$2);
}

Widget _muted(BuildContext context, String text, {double size = 12}) =>
    Text(text, style: TextStyle(fontSize: size, color: Theme.of(context).hintColor));

/// Every average with the arithmetic that produced it (SemesterResult JSON).
class ResultBreakdownView extends StatelessWidget {
  final JMap result;
  const ResultBreakdownView({super.key, required this.result});

  @override
  Widget build(BuildContext context) {
    final average = asDouble(result['average']);
    final reason = str(result['reason']) ?? '';
    final formula = str(result['formula']) ?? '';
    final baskets = maps(result['baskets']);
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Panel(
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Wrap(crossAxisAlignment: WrapCrossAlignment.center, spacing: 10, runSpacing: 4, children: [
            Text(average == null ? 'En attente' : '${num2(average)} / 20', style: const TextStyle(fontSize: 22, fontWeight: FontWeight.w900)),
            verdictBadge(str(result['status'])),
            Text('Crédits : ${result['creditsObtained']} / ${result['creditsTotal']}'),
          ]),
          if (reason.isNotEmpty) Padding(padding: const EdgeInsets.only(top: 6), child: Text(reason)),
          if (formula.isNotEmpty) Padding(padding: const EdgeInsets.only(top: 4), child: _muted(context, formula)),
        ]),
      ),
      for (final b in baskets) _basket(context, b),
    ]);
  }

  Widget _basket(BuildContext context, JMap b) {
    final retake = (b['retakeSubjectIds'] is List) ? (b['retakeSubjectIds'] as List).map((e) => asInt(e)).toSet() : <int?>{};
    return Panel(
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          Expanded(child: Text(str(b['name']) ?? '', style: const TextStyle(fontWeight: FontWeight.w800))),
          Text(num2(b['average']), style: const TextStyle(fontWeight: FontWeight.w900)),
          const SizedBox(width: 8),
          verdictBadge(str(b['status'])),
        ]),
        if ((str(b['formula']) ?? '').isNotEmpty) Padding(padding: const EdgeInsets.only(top: 2), child: _muted(context, str(b['formula'])!)),
        const Divider(height: 18),
        for (final s in maps(b['subjects']))
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 5),
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
                Expanded(
                  child: Wrap(spacing: 6, crossAxisAlignment: WrapCrossAlignment.center, children: [
                    Text(str(s['name']) ?? '', style: const TextStyle(fontWeight: FontWeight.w700)),
                    if (retake.contains(asInt(s['subjectId']))) const Badge2('rattrapage', color: EduColors.red),
                  ]),
                ),
                Text(
                  asDouble(s['average']) != null
                      ? num2(s['average'])
                      : (asDouble(s['provisional']) == null ? '-' : '${num2(s['provisional'])} (prov.)'),
                  style: const TextStyle(fontWeight: FontWeight.w800),
                ),
              ]),
              for (final c in maps(s['components']))
                _muted(context, '${kTypeLabel[str(c['type'])] ?? str(c['type']) ?? ''} : ${asDouble(c['average']) == null ? 'manquante' : num2(c['average'])} × ${c['weight']}'),
              _muted(context, 'Coef. ${s['coefficient']} · Crédits ${s['credits']}'),
            ]),
          ),
      ]),
    );
  }
}

/// All the years of a student (HistoryView.years).
class AcademicHistoryList extends StatelessWidget {
  final List<JMap> years;
  const AcademicHistoryList({super.key, required this.years});

  Widget _semester(BuildContext context, String title, JMap? e) {
    if (e == null) return _muted(context, '$title : -');
    final retakeAvg = asDouble(e['retakeAverage']);
    final shown = retakeAvg ?? asDouble(e['average']);
    final status = str(e['retakeStatus']) ?? str(e['status']);
    return Padding(
      padding: const EdgeInsets.only(top: 8),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          Expanded(child: Text(title, style: const TextStyle(fontWeight: FontWeight.w700))),
          Text(num2(shown), style: const TextStyle(fontWeight: FontWeight.w900)),
          const SizedBox(width: 8),
          verdictBadge(status),
        ]),
        if (retakeAvg != null) _muted(context, 'Après rattrapage (avant : ${num2(e['average'])})'),
        _muted(context, 'Crédits ${e['credits']}/${e['creditsTotal']}'),
        if (str(e['phase']) != 'PUBLISHED') Text('${kPhase[str(e['phase'])]?.$1 ?? str(e['phase']) ?? ''} (non publié)', style: const TextStyle(fontSize: 12, color: EduColors.orange)),
      ]),
    );
  }

  @override
  Widget build(BuildContext context) {
    if (years.isEmpty) return const EmptyState("Aucun résultat dans l'historique pour le moment.", icon: Icons.history_edu_outlined);
    return Column(children: [
      for (final y in years)
        Panel(
          title: '${str(y['academicYear']) ?? ''} · ${str(y['className']) ?? ''}',
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            if ((str(y['level']) ?? '').isNotEmpty) _muted(context, str(y['level'])!),
            _semester(context, 'Semestre 1', y['s1'] is Map ? Map<String, dynamic>.from(y['s1'] as Map) : null),
            _semester(context, 'Semestre 2', y['s2'] is Map ? Map<String, dynamic>.from(y['s2'] as Map) : null),
            if (y['annual'] is Map) ...[
              const Divider(height: 20),
              Row(children: [
                const Expanded(child: Text('Année', style: TextStyle(fontWeight: FontWeight.w700))),
                Text(num2((y['annual'] as Map)['average']), style: const TextStyle(fontWeight: FontWeight.w900)),
                const SizedBox(width: 8),
                verdictBadge(str((y['annual'] as Map)['status'])),
              ]),
              _muted(context, 'Crédits ${(y['annual'] as Map)['credits']}/${(y['annual'] as Map)['creditsTotal']}'),
              if (str((y['annual'] as Map)['phase']) != 'PUBLISHED')
                Text('${kPhase[str((y['annual'] as Map)['phase'])]?.$1 ?? ''} (non publié)', style: const TextStyle(fontSize: 12, color: EduColors.orange)),
            ],
          ]),
        ),
    ]);
  }
}
