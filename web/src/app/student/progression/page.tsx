"use client";

import { useEffect, useState } from "react";
import { StudentShell } from "@/components/StudentShell";
import { ErrorBox, PageHeader } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { DECISION, StudentProgression } from "@/lib/progression";
import { num } from "@/lib/results";

export default function StudentProgressionPage() {
  const [items, setItems] = useState<StudentProgression[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    apiFetch<StudentProgression[]>("/api/student/progression").then(setItems).catch((e) => e instanceof ApiError && e.status !== 401 && setError(e.message)).finally(() => setLoading(false));
  }, []);

  return (
    <StudentShell>
      <PageHeader title="Passage en année supérieure" subtitle="La décision de passage prise après la délibération annuelle, publiée par l'administration." />
      <ErrorBox message={error} />
      {!loading && items.length === 0 && <p className="mt-6 rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Aucune décision publiée pour le moment. Vous serez prévenu(e) dès sa publication.</p>}
      <div className="mt-6 space-y-4">
        {items.map((p) => (
          <article key={p.classId} className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
            <p className="text-sm text-slate-500">{p.className} · {p.academicYear}</p>
            <p className="mt-2"><span className={`rounded-full px-4 py-1.5 text-sm font-semibold ${DECISION[p.decision]?.cls ?? ""}`}>{DECISION[p.decision]?.label ?? p.decision}</span></p>
            <p className="mt-3 text-sm text-slate-700">Moyenne annuelle : <span className="font-semibold">{num(p.annualAverage)}</span> · Crédits : {p.credits}/{p.creditsTotal}{p.missingCredits > 0 ? ` (${p.missingCredits} manquant(s))` : ""}</p>
            {p.byJury ? <p className="mt-2 text-sm text-slate-600">Cette décision a été prise par le jury de délibération.</p> : p.explanation && <p className="mt-2 text-sm text-slate-600">{p.explanation}</p>}
          </article>
        ))}
      </div>
    </StudentShell>
  );
}