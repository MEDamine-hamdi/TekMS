"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import { AdminShell } from "@/components/AdminShell";
import { ErrorBox, PageHeader, inputCls, primaryBtn, smallBtn } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { Avail, TASK_STATUS, TaskRow, dayLabel, explain, slotText } from "@/lib/tasks";

export default function AdminTasksPage() {
  const [rows, setRows] = useState<TaskRow[]>([]);
  const [filter, setFilter] = useState("");
  const [show, setShow] = useState(false);
  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [date, setDate] = useState("");
  const [start, setStart] = useState("");
  const [end, setEnd] = useState("");
  const [avail, setAvail] = useState<Avail[]>([]);
  const [picked, setPicked] = useState<number[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);
  const today = new Date().toISOString().slice(0, 10);

  const load = useCallback(async () => {
    try {
      setRows(await apiFetch<TaskRow[]>(`/api/admin/tasks${filter ? `?status=${filter}` : ""}`));
      setError(null);
    } catch (e) {
      if (e instanceof ApiError && e.status !== 401) setError(explain(e.message, e.status));
    }
  }, [filter]);
  useEffect(() => {
    load();
  }, [load]);

  // the permanent professors, free or busy, for the chosen slot
  useEffect(() => {
    setPicked([]);
    if (!date || (start && !end) || (!start && end) || (start && end && end <= start)) {
      setAvail([]);
      return;
    }
    const q = `date=${date}${start ? `&start=${start}&end=${end}` : ""}`;
    apiFetch<Avail[]>(`/api/admin/tasks/available?${q}`).then(setAvail).catch((e) => e instanceof ApiError && setError(explain(e.message, e.status)));
  }, [date, start, end]);

  async function create(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    setInfo(null);
    try {
      await apiFetch("/api/admin/tasks", { method: "POST", body: JSON.stringify({ title: title.trim(), description: description.trim() || null, date, startTime: start || null, endTime: end || null, professorIds: picked }) });
      setInfo(`Tâche attribuée à ${picked.length} professeur(s) : ils sont prévenus.`);
      setTitle("");
      setDescription("");
      setPicked([]);
      await load();
    } catch (err) {
      if (err instanceof ApiError) setError(explain(err.message, err.status));
    }
  }

  async function cancel(t: TaskRow) {
    const reason = window.prompt(`Annuler la tâche « ${t.title} » ? Motif (facultatif)`);
    if (reason === null) return;
    try {
      await apiFetch(`/api/admin/tasks/${t.id}/cancel`, { method: "POST", body: JSON.stringify({ reason }) });
      await load();
    } catch (err) {
      if (err instanceof ApiError) setError(explain(err.message, err.status));
    }
  }

  return (
    <AdminShell>
      <PageHeader title="Tâches" subtitle="Attribuez des tâches aux professeurs permanents qui sont libres (pas de cours, pas de surveillance à ce moment)." action={<button onClick={() => setShow((v) => !v)} className={primaryBtn}>{show ? "Fermer" : "+ Nouvelle tâche"}</button>} />
      <ErrorBox message={error} />
      {info && <p className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-700">{info}</p>}

      {show && (
        <form onSubmit={create} className="mt-6 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="grid gap-4 sm:grid-cols-3">
            <label className="block text-sm font-medium text-slate-700 sm:col-span-3">Titre<input required maxLength={200} value={title} onChange={(e) => setTitle(e.target.value)} className={inputCls} /></label>
            <label className="block text-sm font-medium text-slate-700 sm:col-span-3">Description<textarea rows={2} maxLength={2000} value={description} onChange={(e) => setDescription(e.target.value)} className={inputCls} /></label>
            <label className="block text-sm font-medium text-slate-700">Date<input type="date" required min={today} value={date} onChange={(e) => setDate(e.target.value)} className={inputCls} /></label>
            <label className="block text-sm font-medium text-slate-700">Début (facultatif)<input type="time" value={start} onChange={(e) => setStart(e.target.value)} className={inputCls} /></label>
            <label className="block text-sm font-medium text-slate-700">Fin (facultatif)<input type="time" value={end} onChange={(e) => setEnd(e.target.value)} className={inputCls} /></label>
          </div>
          <p className="mt-5 text-sm font-semibold text-slate-900">Professeurs permanents {start ? "libres sur ce créneau" : "(choisissez un créneau pour voir qui est libre)"}</p>
          <div className="mt-2 grid gap-2 sm:grid-cols-2">
            {avail.length === 0 && <p className="text-sm text-slate-500">{date ? "Aucun professeur permanent." : "Choisissez une date."}</p>}
            {avail.map((p) => (
              <label key={p.id} className={`flex items-start gap-3 rounded-xl border px-3 py-2 text-sm ${p.free ? "border-slate-200 text-slate-800" : "border-slate-100 bg-slate-50 text-slate-400"}`}>
                <input type="checkbox" disabled={!p.free} className="mt-1 h-4 w-4 accent-blue-600" checked={picked.includes(p.id)} onChange={() => setPicked((x) => (x.includes(p.id) ? x.filter((i) => i !== p.id) : [...x, p.id]))} />
                <span><span className="font-medium">{p.name}</span>{!p.free && <span className="block text-xs">Occupé : {p.reason}</span>}</span>
              </label>
            ))}
          </div>
          <button type="submit" disabled={picked.length === 0} className={`mt-5 ${primaryBtn}`}>Attribuer la tâche ({picked.length})</button>
        </form>
      )}

      <div className="mt-6"><select value={filter} onChange={(e) => setFilter(e.target.value)} className={`${inputCls} mt-0 w-56`}>
        <option value="">Toutes les tâches</option><option value="ASSIGNED">À faire</option><option value="IN_PROGRESS">En cours</option><option value="DONE">Terminées</option><option value="CANCELLED">Annulées</option>
      </select></div>
      <div className="mt-4 space-y-3">
        {rows.length === 0 && <p className="rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Aucune tâche.</p>}
        {rows.map((t) => (
          <article key={t.id} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <p className="font-semibold text-slate-900">{t.title}</p>
                <p className="text-sm text-slate-600">{t.professorName} · {dayLabel(t.date)} · {slotText(t)}</p>
                {t.description && <p className="mt-1 text-sm text-slate-500">{t.description}</p>}
              </div>
              <span className={`rounded-full px-3 py-1 text-xs font-semibold ${TASK_STATUS[t.status].cls}`}>{TASK_STATUS[t.status].label}</span>
            </div>
            {t.professorNote && <p className="mt-2 rounded-xl bg-slate-50 px-3 py-2 text-sm text-slate-700">Note du professeur : {t.professorNote}</p>}
            {t.cancelReason && <p className="mt-2 text-sm text-slate-500">Motif d&apos;annulation : {t.cancelReason}</p>}
            {(t.status === "ASSIGNED" || t.status === "IN_PROGRESS") && <button onClick={() => cancel(t)} className={`mt-3 ${smallBtn} text-red-600`}>Annuler la tâche</button>}
          </article>
        ))}
      </div>
    </AdminShell>
  );
}