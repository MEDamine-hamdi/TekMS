"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import { StudentShell } from "@/components/StudentShell";
import { ErrorBox, PageHeader, inputCls, primaryBtn, smallBtn } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { COMPLAINT_STATUS, ComplaintDetail, ComplaintRow, EVENT_LABEL, Target, explainComplaint, isActive, semesterLabel } from "@/lib/complaints";
import { num, stamp } from "@/lib/results";

export default function StudentComplaintsPage() {
  const [targets, setTargets] = useState<Target[]>([]);
  const [rows, setRows] = useState<ComplaintRow[]>([]);
  const [key, setKey] = useState("");
  const [subjectId, setSubjectId] = useState("");
  const [message, setMessage] = useState("");
  const [detail, setDetail] = useState<ComplaintDetail | null>(null);
  const [reply, setReply] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const [t, r] = await Promise.all([apiFetch<Target[]>("/api/student/complaints/targets"), apiFetch<ComplaintRow[]>("/api/student/complaints")]);
      setTargets(t);
      setRows(r);
    } catch (e) {
      if (e instanceof ApiError && e.status !== 401) setError(explainComplaint(e.message, e.status));
    }
  }, []);
  useEffect(() => {
    load();
  }, [load]);

  const target = targets.find((t) => `${t.classId}-${t.semester}` === key) ?? null;

  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!target) return;
    setBusy(true);
    setError(null);
    setInfo(null);
    try {
      await apiFetch<ComplaintDetail>("/api/student/complaints", {
        method: "POST",
        body: JSON.stringify({ classId: target.classId, semester: target.semester, subjectId: subjectId ? Number(subjectId) : null, message: message.trim() }),
      });
      setInfo("Réclamation envoyée : l'administration va l'examiner et vous serez prévenu(e) de la décision.");
      setMessage("");
      setSubjectId("");
      await load();
    } catch (err) {
      if (err instanceof ApiError) setError(explainComplaint(err.message, err.status));
    } finally {
      setBusy(false);
    }
  }

  async function open(id: number) {
    setError(null);
    try {
      setDetail(await apiFetch<ComplaintDetail>(`/api/student/complaints/${id}`));
      setReply("");
    } catch (e) {
      if (e instanceof ApiError) setError(explainComplaint(e.message, e.status));
    }
  }

  async function act(path: string, body?: unknown) {
    if (!detail) return;
    setError(null);
    try {
      const d = await apiFetch<ComplaintDetail>(`/api/student/complaints/${detail.row.id}/${path}`, { method: "POST", body: body ? JSON.stringify(body) : undefined });
      setDetail(d);
      setReply("");
      await load();
    } catch (e) {
      if (e instanceof ApiError) setError(explainComplaint(e.message, e.status));
    }
  }

  return (
    <StudentShell>
      <PageHeader title="Réclamations de notes" subtitle="Si vous pensez qu'une note ou une moyenne publiée est erronée, déposez une réclamation. L'administration l'examine et vous répond ici." />
      <ErrorBox message={error} />
      {info && <p className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-700">{info}</p>}

      <form onSubmit={submit} className="mt-6 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
        <h2 className="text-lg font-semibold">Déposer une réclamation</h2>
        {targets.length === 0 ? (
          <p className="mt-3 text-sm text-slate-500">Vous pourrez réclamer dès que vos résultats d&apos;un semestre seront publiés.</p>
        ) : (
          <>
            <div className="mt-4 grid gap-4 sm:grid-cols-2">
              <label className="block text-sm font-medium text-slate-700">Résultats concernés
                <select value={key} onChange={(e) => { setKey(e.target.value); setSubjectId(""); }} className={inputCls} required>
                  <option value="">Choisir...</option>
                  {targets.map((t) => <option key={`${t.classId}-${t.semester}`} value={`${t.classId}-${t.semester}`}>{t.className} · {t.academicYear} · {semesterLabel(t.semester)}</option>)}
                </select>
              </label>
              <label className="block text-sm font-medium text-slate-700">Matière (facultatif)
                <select value={subjectId} onChange={(e) => setSubjectId(e.target.value)} className={inputCls} disabled={!target}>
                  <option value="">Tout le résultat du semestre</option>
                  {target?.subjects.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
                </select>
              </label>
            </div>
            {target && !target.open && <p className="mt-3 rounded-xl bg-amber-50 px-4 py-3 text-sm text-amber-800">{target.closedReason}</p>}
            <label className="mt-4 block text-sm font-medium text-slate-700">Votre message (10 caractères minimum)
              <textarea rows={4} required minLength={10} maxLength={1500} value={message} onChange={(e) => setMessage(e.target.value)} className={inputCls} placeholder="Expliquez ce qui vous semble erroné : note manquante, erreur de calcul, mauvaise pondération..." />
            </label>
            <button type="submit" disabled={busy || !target || !target.open} className={`mt-4 ${primaryBtn}`}>{busy ? "Envoi..." : "Envoyer la réclamation"}</button>
          </>
        )}
      </form>

      <h2 className="mt-8 text-lg font-semibold">Mes réclamations</h2>
      <div className="mt-3 space-y-3">
        {rows.length === 0 && <p className="rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Aucune réclamation.</p>}
        {rows.map((r) => (
          <button key={r.id} onClick={() => open(r.id)} className="flex w-full flex-wrap items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white p-5 text-start shadow-sm transition hover:border-blue-300">
            <div>
              <p className="font-semibold text-slate-900">{r.className} · {semesterLabel(r.semester)}{r.subjectName ? ` · ${r.subjectName}` : ""}</p>
              <p className="text-sm text-slate-500">Déposée le {stamp(r.createdAt)}{r.snapshotAverage !== null ? ` · moyenne contestée ${num(r.snapshotAverage)}` : ""}</p>
            </div>
            <span className={`rounded-full px-3 py-1 text-xs font-semibold ${COMPLAINT_STATUS[r.status]?.cls ?? ""}`}>{COMPLAINT_STATUS[r.status]?.label ?? r.status}</span>
          </button>
        ))}
      </div>

      {detail && (
        <div className="fixed inset-0 z-40 flex items-start justify-center overflow-y-auto bg-slate-900/40 p-4" onClick={() => setDetail(null)}>
          <div className="my-4 w-full max-w-2xl rounded-2xl bg-white p-6 shadow-2xl" onClick={(e) => e.stopPropagation()}>
            <div className="flex items-start justify-between gap-3">
              <div>
                <h2 className="text-lg font-semibold text-slate-900">{detail.row.className} · {semesterLabel(detail.row.semester)}{detail.row.subjectName ? ` · ${detail.row.subjectName}` : ""}</h2>
                <span className={`mt-2 inline-block rounded-full px-3 py-1 text-xs font-semibold ${COMPLAINT_STATUS[detail.row.status]?.cls ?? ""}`}>{COMPLAINT_STATUS[detail.row.status]?.label ?? detail.row.status}</span>
              </div>
              <button onClick={() => setDetail(null)} className={smallBtn}>Fermer</button>
            </div>
            <ErrorBox message={error} />
            {detail.row.resolution && <p className="mt-4 rounded-xl bg-slate-50 px-4 py-3 text-sm text-slate-700">Décision de {detail.row.resolvedBy} : {detail.row.resolution}</p>}
            <div className="mt-4 space-y-2">
              {detail.events.map((ev) => (
                <div key={ev.id} className={`rounded-xl px-4 py-2 text-sm ${ev.actorRole === "STUDENT" ? "bg-blue-50 text-slate-800" : "bg-slate-50 text-slate-800"}`}>
                  <span className="font-semibold">{EVENT_LABEL[ev.action] ?? ev.action}</span> · {ev.actor} · <span className="text-slate-500">{stamp(ev.at)}</span>
                  {ev.message && <span className="block whitespace-pre-wrap text-slate-700">{ev.message}</span>}
                </div>
              ))}
            </div>
            {isActive(detail.row.status) && (
              <div className="mt-4 space-y-3">
                <textarea rows={2} maxLength={1500} value={reply} onChange={(e) => setReply(e.target.value)} className={inputCls} placeholder="Ajouter un message..." />
                <div className="flex flex-wrap gap-2">
                  <button disabled={reply.trim().length === 0} onClick={() => act("comment", { message: reply.trim() })} className={primaryBtn}>Envoyer le message</button>
                  <button onClick={() => window.confirm("Retirer cette réclamation ?") && act("withdraw")} className={`${smallBtn} text-red-600`}>Retirer la réclamation</button>
                </div>
              </div>
            )}
          </div>
        </div>
      )}
    </StudentShell>
  );
}