"use client";

import { AnnualEntry, HistoryYear, SemesterEntry } from "@/lib/history";
import { PHASE, VERDICT, num } from "@/lib/results";

function Verdict({ code }: { code: string }) {
  const v = VERDICT[code];
  return <span className={`rounded-full px-2 text-[11px] font-semibold ${v ? v.cls : ""}`}>{v ? v.label : code}</span>;
}

function Phase({ code }: { code: string }) {
  if (code === "PUBLISHED") return null;
  const p = PHASE[code];
  return <span className="block text-xs text-amber-700">{p ? p.label : code} (non publié)</span>;
}

function SemesterCell({ e }: { e: SemesterEntry | null }) {
  if (!e) return <span className="text-slate-400">-</span>;
  const shown = e.retakeAverage !== null ? e.retakeAverage : e.average;
  const status = e.retakeStatus !== null ? e.retakeStatus : e.status;
  return (
    <div>
      <span className="font-semibold text-slate-900">{num(shown)}</span> <Verdict code={status} />
      {e.retakeAverage !== null && <span className="block text-xs text-slate-500">Après rattrapage (avant : {num(e.average)})</span>}
      <span className="block text-xs text-slate-500">Crédits {e.credits}/{e.creditsTotal}</span>
      <Phase code={e.phase} />
    </div>
  );
}

function AnnualCell({ e }: { e: AnnualEntry | null }) {
  if (!e) return <span className="text-slate-400">-</span>;
  return (
    <div>
      <span className="font-semibold text-slate-900">{num(e.average)}</span> <Verdict code={e.status} />
      <span className="block text-xs text-slate-500">Crédits {e.credits}/{e.creditsTotal}</span>
      <Phase code={e.phase} />
    </div>
  );
}

/** All the years of a student: semesters (after retake when there is one) and annual result. */
export function AcademicHistoryTable({ years }: { years: HistoryYear[] }) {
  if (years.length === 0) {
    return <p className="rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Aucun résultat dans l&apos;historique pour le moment.</p>;
  }
  return (
    <div className="overflow-x-auto rounded-2xl border border-slate-200 bg-white shadow-sm" data-keep-table>
      <table data-keep-table className="w-full text-left text-sm">
        <thead className="bg-slate-50 text-xs uppercase text-slate-500">
          <tr><th className="px-5 py-3">Année</th><th className="px-5 py-3">Classe</th><th className="px-5 py-3">Semestre 1</th><th className="px-5 py-3">Semestre 2</th><th className="px-5 py-3">Année</th></tr>
        </thead>
        <tbody className="divide-y divide-slate-100">
          {years.map((y) => (
            <tr key={y.classId} className="align-top">
              <td className="px-5 py-3 font-semibold text-slate-900">{y.academicYear}</td>
              <td className="px-5 py-3 text-slate-700">{y.className}{y.level ? <span className="block text-xs text-slate-500">{y.level}</span> : null}</td>
              <td className="px-5 py-3"><SemesterCell e={y.s1} /></td>
              <td className="px-5 py-3"><SemesterCell e={y.s2} /></td>
              <td className="px-5 py-3"><AnnualCell e={y.annual} /></td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}