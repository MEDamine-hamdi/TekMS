"use client";

import { useCallback, useEffect, useState } from "react";
import { AdminShell } from "@/components/AdminShell";
import { ErrorBox, PageHeader, inputCls, primaryBtn, smallBtn } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { COMPLAINT_STATUS, ComplaintDetail, ComplaintRow, ComplaintRules, EVENT_LABEL, explainComplaint, isActive, semesterLabel } from "@/lib/complaints";
import { num, stamp } from "@/lib/results";

export default function AdminComplaintsPage() {
  const [rows, setRows] = useState<ComplaintRow[]>([]);
  const [filter, setFilter] = useState("ACTIVE");
  const [rules, setRules] = useState<ComplaintRules | null>(null);
  const [detail, setDetail] = useState<ComplaintDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);

  const fail = (e: unknown) => {
    if (e instanceof ApiError && e.status !== 401) setError(e.status === 403 ? "Vous n'avez pas la permission de gérer les résultats académiques." : explainComplaint(e.message, e.status));
  };

  const load = useCallback(async () => {
    try {
      setRows(await apiFetch<ComplaintRow[]>(`/api/admin/academic/complaints?status=${filter}`));
      setError(null);
    } catch (e) {
      fail(e);
    }
  }, [filter]);
  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    apiFetch<ComplaintRules>("/api/admin/academic/complaint-rules").then(setRules).catch(fail);
  }, []);

  async function saveRules() {
    if (!rules) return;
    setError(null);
    setInfo(null);
    try {
      setRules(await apiFetch<ComplaintRules>("/api/admin/academic/complaint-rules", { method: "PUT", body: JSON.stringify(rules) }));
      setInfo("Règles enregistrées.");
    } catch (e) {
      fail(e);
    }
  }

  async function open(id: number) {
    setError(null);
    try {
      setDetail(await apiFetch<ComplaintDetail>(`/api/admin/academic/complaints/${id}`));
    } catch (e) {
      fail(e);
    }
  }

  async function act(path: string, label: string | null) {
    if (!detail) return;
    let body: { message: string } | undefined;
    if (label !== null) {
      const text = window.prompt(label);
      if (!text || !text.trim()) return;
      body = { message: text.trim() };
    }
    setError(null);
    setInfo(null);
    try {
      const d = await apiFetch<ComplaintDetail>(`/api/admin/academic/complaints/${detail.row.id}/${path}`, { method: "POST", body: body ? JSON.stringify(body) : undefined });
      setDetail(d);
      await load();
    } catch (e) {
      fail(e);
    }
  }

  const r = detail?.row ?? null;

  return (
    <AdminShell>
      <PageHeader title="Réclamations de notes" subtitle="Examinez les réclamations des étudiants sur leurs résultats publiés. Une réclamation acceptée se traite en rouvrant les résultats, en corrigeant la note, puis en recalculant." />
      <ErrorBox message={error} />
      {info && <p className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-700">{info}</p>}

      {rules && (
        <section className="mt-6 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <h2 className="text-lg font-semibold">Règles de l&apos;établissement</h2>
          <div className="mt-4 grid gap-4 sm:grid-cols-2">
            <label className="block text-sm font-medium text-slate-700">Délai pour réclamer après la publication (jours, 0 = illimité)
              <input type="number" min={0} max={365} value={rules.windowDays} onChange={(e) => setRules({ ...rules, windowDays: Number(e.target.value) })} className={inputCls} />
            </label>
            <label className="block text-sm font-medium text-slate-700">Réclamations en cours autorisées par étudiant
              <input type="number" min={1} max={50} value={rules.maxOpen} onChange={(e) => setRules({ ...rules, maxOpen: Number(e.target.value) })} className={inputCls} />
            </label>
          </div>
          <button onClick={saveRules} className={`mt-5 ${primaryBtn}`}>Enregistrer</button>
        </section>
      )}

      <div className="mt-6">
        <select value={filter} onChange={(e) => setFilter(e.target.value)} className={`${inputCls} mt-0 w-64`}>
          <option value="ACTIVE">À traiter (déposées et en cours)</option>
          <option value="ACCEPTED">Acceptées</option>
          <option value="REJECTED">Refusées</option>
          <option value="WITHDRAWN">Retirées</option>
          <option value="ALL">Toutes</option>
        </select>
      </div>
      <div className="mt-4 space-y-3">
        {rows.length === 0 && <p className="rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Aucune réclamation.</p>}
        {rows.map((c) => (
          <button key={c.id} onClick={() => open(c.id)} className="flex w-full flex-wrap items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white p-5 text-start shadow-sm transition hover:border-blue-300">
            <div>
              <p className="font-semibold text-slate-900">{c.studentName} <span className="font-normal text-slate-500">({c.studentNumber})</span></p>
              <p className="text-sm text-slate-600">{c.className} · {c.academicYear} · {semesterLabel(c.semester)}{c.subjectName ? ` · ${c.subjectName}` : ""}</p>
              <p className="text-xs text-slate-500">Déposée le {stamp(c.createdAt)}</p>
            </div>
            <span className={`rounded-full px-3 py-1 text-xs font-semibold ${COMPLAINT_STATUS[c.status]?.cls ?? ""}`}>{COMPLAINT_STATUS[c.status]?.label ?? c.status}</span>
          </button>
        ))}
      </div>

      {detail && r && (
        <div className="fixed inset-0 z-40 flex items-start justify-center overflow-y-auto bg-slate-900/40 p-4" onClick={() => setDetail(null)}>
          <div className="my-4 w-full max-w-2xl rounded-2xl bg-white p-6 shadow-2xl" onClick={(e) => e.stopPropagation()}>
            <div className="flex items-start justify-between gap-3">
              <div>
                <h2 className="text-lg font-semibold text-slate-900">{r.studentName} <span className="font-normal text-slate-500">({r.studentNumber})</span></h2>
                <p className="text-sm text-slate-600">{r.className} · {r.academicYear} · {semesterLabel(r.semester)}{r.subjectName ? ` · ${r.subjectName}` : " · résultat du semestre"}</p>
                {r.snapshotAverage !== null && <p className="text-sm text-slate-600">Moyenne contestée : {num(r.snapshotAverage)}</p>}
                <span className={`mt-2 inline-block rounded-full px-3 py-1 text-xs font-semibold ${COMPLAINT_STATUS[r.status]?.cls ?? ""}`}>{COMPLAINT_STATUS[r.status]?.label ?? r.status}</span>
              </div>
              <button onClick={() => setDetail(null)} className={smallBtn}>Fermer</button>
            </div>
            <ErrorBox message={error} />
            <div className="mt-4 space-y-2">
              {detail.events.map((ev) => (
                <div key={ev.id} className={`rounded-xl px-4 py-2 text-sm ${ev.actorRole === "STUDENT" ? "bg-blue-50 text-slate-800" : "bg-slate-50 text-slate-800"}`}>
                  <span className="font-semibold">{EVENT_LABEL[ev.action] ?? ev.action}</span> · {ev.actor} · <span className="text-slate-500">{stamp(ev.at)}</span>
                  {ev.message && <span className="block whitespace-pre-wrap text-slate-700">{ev.message}</span>}
                </div>
              ))}
            </div>
            {isActive(r.status) && (
              <div className="mt-5 flex flex-wrap gap-2 border-t border-slate-100 pt-4">
                {r.status === "OPEN" && <button onClick={() => act("take", null)} className={smallBtn}>Prendre en charge</button>}
                <button onClick={() => act("comment", "Votre message à l'étudiant")} className={smallBtn}>Répondre à l&apos;étudiant</button>
                <button onClick={() => act("accept", "Décision : expliquez la correction qui sera faite (visible par l'étudiant)")} className={primaryBtn}>Accepter</button>
                <button onClick={() => act("reject", "Motif du refus (visible par l'étudiant)")} className={`${smallBtn} text-red-600`}>Refuser</button>
              </div>
            )}
          </div>
        </div>
      )}
    </AdminShell>
  );
}