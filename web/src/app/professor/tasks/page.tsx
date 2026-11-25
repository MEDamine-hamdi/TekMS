"use client";

import { useCallback, useEffect, useState } from "react";
import { ProfessorShell } from "@/components/ProfessorShell";
import { ErrorBox, PageHeader, primaryBtn, smallBtn } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { TASK_STATUS, TaskRow, dayLabel, explain, slotText } from "@/lib/tasks";

export default function ProfessorTasksPage() {
  const [rows, setRows] = useState<TaskRow[]>([]);
  const [error, setError] = useState<string | null>(null);
  const load = useCallback(async () => {
    try {
      setRows(await apiFetch<TaskRow[]>("/api/professor/tasks"));
    } catch (e) {
      if (e instanceof ApiError && e.status !== 401) setError(explain(e.message, e.status));
    }
  }, []);
  useEffect(() => {
    load();
  }, [load]);

  async function act(id: number, path: string, body?: unknown) {
    setError(null);
    try {
      await apiFetch(`/api/professor/tasks/${id}/${path}`, { method: "POST", body: body ? JSON.stringify(body) : undefined });
      await load();
    } catch (e) {
      if (e instanceof ApiError) setError(explain(e.message, e.status));
    }
  }

  const open = rows.filter((t) => t.status === "ASSIGNED" || t.status === "IN_PROGRESS");
  const past = rows.filter((t) => t.status === "DONE" || t.status === "CANCELLED");
  const card = (t: TaskRow) => (
    <article key={t.id} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <p className="font-semibold text-slate-900">{t.title}</p>
          <p className="text-sm text-slate-600">{dayLabel(t.date)} · {slotText(t)}</p>
          {t.description && <p className="mt-1 text-sm text-slate-500">{t.description}</p>}
          <p className="mt-1 text-xs text-slate-400">Attribuée par {t.createdBy}</p>
        </div>
        <span className={`rounded-full px-3 py-1 text-xs font-semibold ${TASK_STATUS[t.status].cls}`}>{TASK_STATUS[t.status].label}</span>
      </div>
      {t.professorNote && <p className="mt-2 rounded-xl bg-slate-50 px-3 py-2 text-sm text-slate-700">Votre note : {t.professorNote}</p>}
      {t.cancelReason && <p className="mt-2 text-sm text-slate-500">Annulée : {t.cancelReason}</p>}
      <div className="mt-3 flex flex-wrap gap-2">
        {t.status === "ASSIGNED" && <button onClick={() => act(t.id, "start")} className={smallBtn}>Commencer</button>}
        {(t.status === "ASSIGNED" || t.status === "IN_PROGRESS") && (
          <button onClick={() => { const note = window.prompt("Note pour l'administration (facultatif)"); if (note !== null) act(t.id, "complete", { note }); }} className={primaryBtn}>Marquer comme terminée</button>
        )}
      </div>
    </article>
  );

  return (
    <ProfessorShell>
      <PageHeader title="Mes tâches" subtitle="Les tâches que l'administration vous confie quand vous n'avez pas cours." />
      <ErrorBox message={error} />
      <div className="mt-6 space-y-3">
        {open.length === 0 && <p className="rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Aucune tâche en cours.</p>}
        {open.map(card)}
      </div>
      {past.length > 0 && (<><h2 className="mt-8 text-lg font-semibold">Terminées et annulées</h2><div className="mt-3 space-y-3">{past.map(card)}</div></>)}
    </ProfessorShell>
  );
}