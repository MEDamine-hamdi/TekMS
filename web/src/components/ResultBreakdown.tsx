"use client";

import { SemesterResult, TYPE_LABEL, VERDICT, num } from "@/lib/results";

function Badge({ code }: { code: string }) {
  const v = VERDICT[code] ?? { label: code, cls: "bg-slate-200 text-slate-700" };
  return <span className={`rounded-full px-3 py-1 text-xs font-semibold ${v.cls}`}>{v.label}</span>;
}

/** Every average with the arithmetic that produced it. */
export function ResultBreakdown({ result }: { result: SemesterResult }) {
  return (
    <div className="space-y-4">
      <div className="rounded-2xl bg-slate-50 p-4">
        <div className="flex flex-wrap items-center gap-3">
          <p className="text-2xl font-extrabold text-slate-900">{result.average === null ? "En attente" : num(result.average)}<span className="text-sm font-medium text-slate-500">{result.average === null ? "" : " / 20"}</span></p>
          <Badge code={result.status} />
          <span className="text-sm text-slate-600">Crédits : {result.creditsObtained} / {result.creditsTotal}</span>
        </div>
        {result.reason && <p className="mt-2 text-sm text-slate-700">{result.reason}</p>}
        {result.formula && <p className="mt-1 break-words text-xs text-slate-500">{result.formula}</p>}
      </div>
      {result.baskets.map((b) => (
        <section key={b.id} className="rounded-2xl border border-slate-200 p-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h4 className="font-semibold text-slate-900">{b.name}</h4>
            <span className="flex items-center gap-2 text-sm"><span className="font-bold text-slate-900">{b.average === null ? "-" : num(b.average)}</span><Badge code={b.status} /></span>
          </div>
          <p className="mt-1 break-words text-xs text-slate-500">{b.formula}</p>
          <div className="mt-3 overflow-x-auto" data-keep-table>
            <table data-keep-table className="w-full text-left text-sm">
              <thead><tr className="text-xs uppercase text-slate-400"><th className="py-1 pe-3">Matière</th><th className="py-1 pe-3">Évaluations</th><th className="py-1 pe-3">Moyenne</th><th className="py-1 pe-3">Coef.</th><th className="py-1">Crédits</th></tr></thead>
              <tbody className="divide-y divide-slate-100">
                {b.subjects.map((s) => (
                  <tr key={s.subjectId} className="align-top">
                    <td className="py-2 pe-3 font-medium text-slate-800">{s.name}{b.retakeSubjectIds.includes(s.subjectId) && <span className="ms-2 rounded bg-red-50 px-1.5 text-[11px] font-semibold text-red-700">rattrapage</span>}</td>
                    <td className="py-2 pe-3 text-slate-600">{s.components.map((c) => <span key={c.type} className="block">{TYPE_LABEL[c.type] ?? c.type} : {c.average === null ? "manquante" : `${num(c.average)}`} × {c.weight}</span>)}</td>
                    <td className="py-2 pe-3 font-semibold text-slate-900" title={s.formula}>{s.average === null ? (s.provisional === null ? "-" : `${num(s.provisional)} (prov.)`) : num(s.average)}</td>
                    <td className="py-2 pe-3 text-slate-600">{s.coefficient}</td>
                    <td className="py-2 text-slate-600">{s.credits}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      ))}
    </div>
  );
}