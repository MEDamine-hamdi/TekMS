"use client";

import { useCallback, useEffect, useState } from "react";
import { AdminShell } from "@/components/AdminShell";
import { ErrorBox, PageHeader, inputCls, primaryBtn, smallBtn } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { fetchBlobUrl } from "@/lib/blob";

type Row = { id: number; kind: "ATTESTATION" | "REPORT"; status: "SUBMITTED" | "ACCEPTED" | "REJECTED"; studentName: string; studentNumber: string; internshipTitle: string; company: string | null; fileName: string | null; submittedAt: string; reviewedBy: string | null; reviewedAt: string | null; reviewNote: string | null };
const STATUS = { SUBMITTED: { label: "À vérifier", cls: "bg-amber-100 text-amber-800" }, ACCEPTED: { label: "Accepté", cls: "bg-emerald-100 text-emerald-700" }, REJECTED: { label: "Refusé", cls: "bg-red-100 text-red-700" } } as const;
const stamp = (iso: string) => new Date(iso).toLocaleString(undefined, { day: "2-digit", month: "short", hour: "2-digit", minute: "2-digit" });

export default function AdminInternshipDocumentsPage() {
  const [rows, setRows] = useState<Row[]>([]);
  const [filter, setFilter] = useState("SUBMITTED");
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      setRows(await apiFetch<Row[]>(`/api/admin/internship-documents${filter ? `?status=${filter}` : ""}`));
      setError(null);
    } catch (e) {
      if (e instanceof ApiError && e.status !== 401) setError(e.status === 403 ? "Vous n'avez pas la permission de gérer les stages." : e.message);
    }
  }, [filter]);
  useEffect(() => {
    load();
  }, [load]);

  async function open(id: number) {
    try {
      const url = await fetchBlobUrl(`/api/admin/internship-documents/${id}/file`);
      window.open(url, "_blank", "noopener");
      setTimeout(() => URL.revokeObjectURL(url), 60000);
    } catch {
      setError("Ouverture impossible.");
    }
  }
  async function decide(id: number, accept: boolean) {
    const text = accept ? window.prompt("Note pour l'étudiant (facultatif)") : window.prompt("Motif du refus (visible par l'étudiant)");
    if (text === null || (!accept && !text.trim())) return;
    try {
      await apiFetch(`/api/admin/internship-documents/${id}/${accept ? "accept" : "reject"}`, { method: "POST", body: JSON.stringify(accept ? { note: text } : { reason: text.trim() }) });
      await load();
    } catch (e) {
      if (e instanceof ApiError) setError(e.message);
    }
  }

  return (
    <AdminShell>
      <PageHeader title="Documents de stage" subtitle="Attestations et rapports de stage déposés par les étudiants." />
      <ErrorBox message={error} />
      <div className="mt-6"><select value={filter} onChange={(e) => setFilter(e.target.value)} className={`${inputCls} mt-0 w-56`}><option value="SUBMITTED">À vérifier</option><option value="ACCEPTED">Acceptés</option><option value="REJECTED">Refusés</option><option value="">Tous</option></select></div>
      <div className="mt-4 space-y-3">
        {rows.length === 0 && <p className="rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Aucun document.</p>}
        {rows.map((r) => (
          <article key={r.id} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <p className="font-semibold text-slate-900">{r.kind === "REPORT" ? "Rapport de stage" : "Attestation de stage"} · {r.studentName} <span className="font-normal text-slate-500">({r.studentNumber})</span></p>
                <p className="text-sm text-slate-600">{r.internshipTitle}{r.company ? ` · ${r.company}` : ""}</p>
                <p className="text-xs text-slate-500">Déposé le {stamp(r.submittedAt)} · {r.fileName}</p>
              </div>
              <span className={`rounded-full px-3 py-1 text-xs font-semibold ${STATUS[r.status].cls}`}>{STATUS[r.status].label}</span>
            </div>
            {r.reviewedBy && <p className="mt-2 text-sm text-slate-600">Décision de {r.reviewedBy}{r.reviewNote ? ` : ${r.reviewNote}` : ""}</p>}
            <div className="mt-3 flex flex-wrap gap-2">
              <button onClick={() => open(r.id)} className={smallBtn}>Ouvrir le fichier</button>
              {r.status === "SUBMITTED" && <><button onClick={() => decide(r.id, true)} className={primaryBtn}>Accepter</button><button onClick={() => decide(r.id, false)} className={`${smallBtn} text-red-600`}>Refuser</button></>}
            </div>
          </article>
        ))}
      </div>
    </AdminShell>
  );
}