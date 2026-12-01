"use client";

import { useCallback, useEffect, useState } from "react";
import { ProfessorShell } from "@/components/ProfessorShell";
import { ErrorBox, PageHeader, primaryBtn, smallBtn } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { GRADE_STATUS, ProfSlot, SESSION_STATUS, explainRetake, hour, shortDay } from "@/lib/retakes";

export default function ProfessorRetakesPage() {
  const [slots, setSlots] = useState<ProfSlot[]>([]);
  const [values, setValues] = useState<Record<number, string>>({});
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const data = await apiFetch<ProfSlot[]>("/api/professor/retakes");
      setSlots(data);
      const next: Record<number, string> = {};
      data.forEach((s) => s.entries.forEach((e) => { next[e.id] = e.grade === null ? "" : String(e.grade); }));
      setValues(next);
    } catch (e) {
      if (e instanceof ApiError && e.status !== 401) setError(explainRetake(e.message, e.status));
    }
  }, []);
  useEffect(() => {
    load();
  }, [load]);

  async function save(entryId: number, absent: boolean) {
    setError(null);
    setInfo(null);
    try {
      const raw = (values[entryId] ?? "").replace(",", ".").trim();
      if (!absent && raw === "") {
        setError("Saisissez une note ou cochez absent.");
        return;
      }
      await apiFetch(`/api/professor/retakes/entries/${entryId}`, { method: "PUT", body: JSON.stringify({ grade: absent ? null : Number(raw), absent }) });
      await load();
    } catch (e) {
      if (e instanceof ApiError) setError(explainRetake(e.message, e.status));
    }
  }
  async function submit(slotId: number) {
    if (!window.confirm("Soumettre ces notes pour validation ? Vous ne pourrez plus les modifier sans l'accord de l'administration.")) return;
    setError(null);
    setInfo(null);
    try {
      await apiFetch<void>(`/api/professor/retakes/slots/${slotId}/submit`, { method: "POST" });
      setInfo("Notes soumises : un agent de l'administration va les valider.");
      await load();
    } catch (e) {
      if (e instanceof ApiError) setError(explainRetake(e.message, e.status));
    }
  }

  return (
    <ProfessorShell>
      <PageHeader title="Rattrapages" subtitle="Les examens de rattrapage qui vous sont attribués : saisissez les notes à partir du jour de l'examen, puis soumettez-les à l'administration." />
      <ErrorBox message={error} />
      {info && <p className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-700">{info}</p>}
      <div className="mt-6 space-y-6">
        {slots.length === 0 && <p className="rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Aucun examen de rattrapage ne vous est attribué pour le moment.</p>}
        {slots.map((s) => {
          const editable = s.canEnter;
          const pending = s.entries.filter((e) => e.gradeStatus === "DRAFT" || (e.gradeStatus === "EMPTY" && e.participation === "ABSENT")).length;
          return (
            <section key={s.slotId} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div><h2 className="text-lg font-semibold text-slate-900">{s.subjectName}</h2><p className="text-sm text-slate-600">{s.className} · {s.semester === "S1" ? "Semestre 1" : "Semestre 2"} · {s.sessionName}</p><p className="text-sm text-slate-600">{shortDay(s.date)} · {hour(s.startTime)}-{hour(s.endTime)}{s.room ? ` · salle ${s.room}` : ""}</p></div>
                <span className={`rounded-full px-3 py-1 text-xs font-semibold ${SESSION_STATUS[s.sessionStatus]?.cls ?? ""}`}>{SESSION_STATUS[s.sessionStatus]?.label}</span>
              </div>
              {!editable && s.sessionStatus === "SCHEDULED" && <p className="mt-3 rounded-xl bg-slate-50 px-4 py-2 text-sm text-slate-600">La saisie des notes ouvre le jour de l&apos;examen.</p>}
              <div className="mt-4 overflow-x-auto" data-keep-table>
                <table data-keep-table className="w-full text-left text-sm">
                  <thead><tr className="text-xs uppercase text-slate-400"><th className="py-1 pe-3">Étudiant</th><th className="py-1 pe-3">Note</th><th className="py-1 pe-3">État</th><th className="py-1" /></tr></thead>
                  <tbody className="divide-y divide-slate-100">
                    {s.entries.map((e) => {
                      const locked = !editable || e.gradeStatus === "SUBMITTED" || e.gradeStatus === "VALIDATED";
                      return (
                        <tr key={e.id}>
                          <td className="py-2 pe-3 font-medium text-slate-900">{e.studentName}<span className="block text-xs font-normal text-slate-500">{e.studentNumber}</span></td>
                          <td className="py-2 pe-3">{e.participation === "ABSENT" ? <span className="font-semibold text-red-600">Absent</span> : <input type="number" min={0} step="any" disabled={locked} value={values[e.id] ?? ""} onChange={(ev) => setValues({ ...values, [e.id]: ev.target.value })} className="w-24 rounded-lg border border-slate-200 px-2 py-1 disabled:bg-slate-50" />}{e.returnNote && <span className="block text-xs text-amber-700">Renvoyée : {e.returnNote}</span>}</td>
                          <td className="py-2 pe-3"><span className={`rounded-full px-3 py-1 text-xs font-semibold ${GRADE_STATUS[e.gradeStatus]?.cls ?? ""}`}>{GRADE_STATUS[e.gradeStatus]?.label}</span></td>
                          <td className="py-2">{!locked && <span className="flex gap-2"><button onClick={() => save(e.id, false)} className={smallBtn}>Enregistrer</button><button onClick={() => save(e.id, true)} className={`${smallBtn} text-red-600`}>Absent</button></span>}</td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
              {editable && <button onClick={() => submit(s.slotId)} disabled={s.entries.length === 0} className={`mt-4 ${primaryBtn}`}>Soumettre les notes pour validation{pending > 0 ? ` (${pending} saisie(s))` : ""}</button>}
            </section>
          );
        })}
      </div>
    </ProfessorShell>
  );
}