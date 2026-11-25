"use client";

import { useCallback, useEffect, useState } from "react";
import { AdminShell } from "@/components/AdminShell";
import { ErrorBox, PageHeader, inputCls, primaryBtn, smallBtn } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";

type Row = {
  id: number; examId: number; subjectName: string; examType: string; date: string; startTime: string; endTime: string; room: string | null;
  needed: number; confirmed: number; professorId: number; professorName: string; professorEmail: string; status: string;
  createdAt: string; decidedBy: string | null; decidedAt: string | null; note: string | null;
};
const STATUS: Record<string, { label: string; cls: string }> = {
  PENDING: { label: "À valider", cls: "bg-amber-100 text-amber-800" },
  APPROVED: { label: "Validée", cls: "bg-emerald-100 text-emerald-700" },
  REJECTED: { label: "Refusée", cls: "bg-red-100 text-red-700" },
  CANCELLED: { label: "Annulée par le professeur", cls: "bg-slate-200 text-slate-600" },
  EXPIRED: { label: "Expirée", cls: "bg-slate-200 text-slate-600" },
};
const day = (iso: string) => new Date(iso + "T12:00:00").toLocaleDateString(undefined, { weekday: "long", day: "2-digit", month: "long", year: "numeric" });
const stamp = (iso: string) => new Date(iso).toLocaleString(undefined, { day: "2-digit", month: "short", hour: "2-digit", minute: "2-digit" });

function explain(e: ApiError): string {
  if (e.status === 403) return "Vous n'avez pas la permission de gérer les examens.";
  if (e.message.includes("tous ses surveillants") || e.message.includes("Complet")) return "Cet examen a déjà tous ses surveillants : refusez la demande.";
  if (e.message.includes("déjà un autre examen")) return "Ce professeur surveille déjà un autre examen à ce moment.";
  if (e.message.includes("a cours")) return "Ce professeur a cours sur ce créneau.";
  if (e.message.includes("cancelled or already over")) return "L'examen est annulé ou déjà passé.";
  return e.message;
}

export default function ExamRequestsPage() {
  const [rows, setRows] = useState<Row[]>([]);
  const [filter, setFilter] = useState("PENDING");
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      setRows(await apiFetch<Row[]>(`/api/admin/exams/requests?status=${filter}`));
      setError(null);
    } catch (e) {
      if (e instanceof ApiError && e.status !== 401) setError(explain(e));
    }
  }, [filter]);
  useEffect(() => {
    load();
  }, [load]);

  async function approve(r: Row) {
    setError(null);
    setInfo(null);
    try {
      await apiFetch(`/api/admin/exams/requests/${r.id}/approve`, { method: "POST" });
      setInfo(`Demande validée : ${r.professorName} surveillera l'examen et en est informé(e).`);
      await load();
    } catch (e) {
      if (e instanceof ApiError) setError(explain(e));
    }
  }
  async function reject(r: Row) {
    const reason = window.prompt("Motif du refus (visible par le professeur)");
    if (!reason || !reason.trim()) return;
    setError(null);
    setInfo(null);
    try {
      await apiFetch(`/api/admin/exams/requests/${r.id}/reject`, { method: "POST", body: JSON.stringify({ reason: reason.trim() }) });
      await load();
    } catch (e) {
      if (e instanceof ApiError) setError(explain(e));
    }
  }

  return (
    <AdminShell>
      <PageHeader title="Demandes de surveillance" subtitle="Les professeurs vacataires choisissent les examens qu'ils souhaitent surveiller : chaque choix doit être validé par un agent." />
      <ErrorBox message={error} />
      {info && <p className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-700">{info}</p>}
      <div className="mt-6">
        <select value={filter} onChange={(e) => setFilter(e.target.value)} className={`${inputCls} mt-0 w-60`}>
          <option value="PENDING">À valider</option><option value="APPROVED">Validées</option><option value="REJECTED">Refusées</option><option value="ALL">Toutes</option>
        </select>
      </div>
      <div className="mt-4 space-y-3">
        {rows.length === 0 && <p className="rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Aucune demande.</p>}
        {rows.map((r) => (
          <article key={r.id} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <p className="font-semibold text-slate-900">{r.professorName} <span className="font-normal text-slate-500">(vacataire)</span></p>
                <p className="text-sm text-slate-700">{r.subjectName} ({r.examType}) · {day(r.date)} · {r.startTime.slice(0, 5)}-{r.endTime.slice(0, 5)}{r.room ? ` · salle ${r.room}` : ""}</p>
                <p className="text-xs text-slate-500">{r.confirmed}/{r.needed} surveillants confirmés · demande du {stamp(r.createdAt)}</p>
              </div>
              <span className={`rounded-full px-3 py-1 text-xs font-semibold ${STATUS[r.status]?.cls ?? ""}`}>{STATUS[r.status]?.label ?? r.status}</span>
            </div>
            {r.decidedBy && <p className="mt-2 text-sm text-slate-600">Décision de {r.decidedBy}{r.note ? ` : ${r.note}` : ""}</p>}
            {r.status === "PENDING" && (
              <div className="mt-3 flex flex-wrap gap-2">
                <button onClick={() => approve(r)} className={primaryBtn}>Valider</button>
                <button onClick={() => reject(r)} className={`${smallBtn} text-red-600`}>Refuser</button>
              </div>
            )}
          </article>
        ))}
      </div>
    </AdminShell>
  );
}