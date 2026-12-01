"use client";

import { useEffect, useState } from "react";
import { ResultBreakdown } from "@/components/ResultBreakdown";
import { StudentShell } from "@/components/StudentShell";
import { ErrorBox, PageHeader } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { PARTICIPATION, SESSION_STATUS, StudentRetakes, hour, shortDay } from "@/lib/retakes";
import { num } from "@/lib/results";

export default function StudentRetakesPage() {
  const [data, setData] = useState<StudentRetakes | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    apiFetch<StudentRetakes>("/api/student/retake-sessions").then(setData).catch((e) => e instanceof ApiError && e.status !== 401 && setError(e.message));
  }, []);

  const none = data && data.eligible.length === 0 && data.sessions.length === 0;
  return (
    <StudentShell>
      <PageHeader title="Rattrapages" subtitle="Les matières que vous devez repasser, les dates de l'examen de rattrapage et vos résultats mis à jour après publication." />
      <ErrorBox message={error} />
      {none && <p className="mt-6 rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Vous n&apos;avez aucun rattrapage à passer.</p>}

      {data && data.eligible.length > 0 && (
        <section className="mt-6">
          <h2 className="text-lg font-semibold">Matières à repasser</h2>
          <div className="mt-3 space-y-3">
            {data.eligible.map((g, i) => (
              <article key={i} className="rounded-2xl border border-amber-200 bg-amber-50 p-5">
                <p className="font-semibold text-slate-900">{g.className} · {g.academicYear} · {g.semester === "S1" ? "Semestre 1" : "Semestre 2"}</p>
                <ul className="mt-2 space-y-1 text-sm text-slate-800">{g.subjects.map((s) => <li key={s.subject}>{s.subject} <span className="text-slate-500">(moyenne {num(s.average)} · {s.basket})</span></li>)}</ul>
                <p className="mt-2 text-xs text-slate-500">Les dates seront communiquées par l&apos;administration.</p>
              </article>
            ))}
          </div>
        </section>
      )}

      {data && data.sessions.map((s) => (
        <section key={s.sessionId} className="mt-8">
          <div className="flex flex-wrap items-center gap-3"><h2 className="text-lg font-semibold">{s.name}</h2><span className={`rounded-full px-3 py-1 text-xs font-semibold ${SESSION_STATUS[s.status]?.cls ?? ""}`}>{SESSION_STATUS[s.status]?.label}</span></div>
          <div className="mt-3 space-y-2">
            {s.subjects.map((x) => (
              <div key={x.subject} className="rounded-2xl border border-slate-200 bg-white px-5 py-3 shadow-sm">
                <p className="font-semibold text-slate-900">{x.subject}</p>
                <p className="text-sm text-slate-600">{x.date ? `${shortDay(x.date)} · ${hour(x.startTime)}-${hour(x.endTime)}${x.room ? ` · salle ${x.room}` : ""}` : "Date à venir"}</p>
                {s.status === "PUBLISHED" && <p className="mt-1 text-sm text-slate-700">{x.participation === "ABSENT" ? "Absent au rattrapage : votre note d'origine est conservée." : `Note d'origine ${num(x.originalGrade)} · rattrapage ${num(x.retakeGrade)} · note retenue ${num(x.finalGrade)}`}</p>}
              </div>
            ))}
          </div>
          {s.status === "PUBLISHED" && s.updated && (
            <div className="mt-4">
              <p className="text-sm text-slate-700">Moyenne du semestre : <span className="font-semibold">{num(s.previousAverage)}</span> avant le rattrapage, <span className="font-semibold">{num(s.updatedAverage)}</span> après.</p>
              <div className="mt-3"><ResultBreakdown result={s.updated} /></div>
            </div>
          )}
        </section>
      ))}
    </StudentShell>
  );
}