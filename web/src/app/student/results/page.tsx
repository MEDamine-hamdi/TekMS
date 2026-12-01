"use client";

import { useEffect, useState } from "react";
import { ResultBreakdown } from "@/components/ResultBreakdown";
import { StudentShell } from "@/components/StudentShell";
import { ErrorBox, PageHeader } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { StudentYear, VERDICT, num } from "@/lib/results";

export default function StudentResultsPage() {
  const [years, setYears] = useState<StudentYear[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    apiFetch<StudentYear[]>("/api/student/results").then(setYears).catch((e) => e instanceof ApiError && e.status !== 401 && setError(e.message)).finally(() => setLoading(false));
  }, []);

  return (
    <StudentShell>
      <PageHeader title="Mes résultats" subtitle="Vos moyennes publiées, avec le détail du calcul : évaluations, matières, paniers, semestres et année." />
      <ErrorBox message={error} />
      {!loading && years.length === 0 && <p className="mt-6 rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Aucun résultat publié pour le moment. Vous serez prévenu(e) dès que l&apos;administration publiera vos résultats.</p>}
      <div className="mt-6 space-y-8">
        {years.map((y) => (
          <section key={y.classId}>
            <h2 className="text-xl font-semibold text-slate-900">{y.className} · {y.academicYear}</h2>
            {y.annual && (
              <div className="mt-3 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
                <div className="flex flex-wrap items-center gap-3"><p className="text-sm font-semibold text-slate-600">Moyenne annuelle</p><p className="text-2xl font-extrabold text-slate-900">{num(y.annual.average)}<span className="text-sm font-medium text-slate-500"> / 20</span></p><span className={`rounded-full px-3 py-1 text-xs font-semibold ${VERDICT[y.annual.status]?.cls ?? ""}`}>{VERDICT[y.annual.status]?.label}</span><span className="text-sm text-slate-600">Crédits : {y.annual.creditsObtained} / {y.annual.creditsTotal}</span></div>
                <p className="mt-2 text-sm text-slate-700">{y.annual.reason}</p>
                <p className="mt-1 break-words text-xs text-slate-500">{y.annual.formula}</p>
              </div>
            )}
            <div className="mt-4 grid gap-6 xl:grid-cols-2">
              {y.s1 && <div><h3 className="mb-2 font-semibold text-slate-800">Semestre 1</h3><ResultBreakdown result={y.s1} /></div>}
              {y.s2 && <div><h3 className="mb-2 font-semibold text-slate-800">Semestre 2</h3><ResultBreakdown result={y.s2} /></div>}
            </div>
          </section>
        ))}
      </div>
    </StudentShell>
  );
}