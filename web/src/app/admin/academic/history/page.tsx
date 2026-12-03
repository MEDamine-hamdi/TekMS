"use client";

import { useEffect, useState } from "react";
import { AcademicHistoryTable } from "@/components/AcademicHistoryTable";
import { AdminShell } from "@/components/AdminShell";
import { ErrorBox, PageHeader, inputCls } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { HistoryView, StudentHit } from "@/lib/history";

export default function AdminHistoryPage() {
  const [q, setQ] = useState("");
  const [hits, setHits] = useState<StudentHit[]>([]);
  const [view, setView] = useState<HistoryView | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const t = setTimeout(() => {
      apiFetch<StudentHit[]>(`/api/admin/academic/students?q=${encodeURIComponent(q)}`).then(setHits).catch((e) => e instanceof ApiError && e.status !== 401 && setError(e.status === 403 ? "Vous n'avez pas la permission de gérer les résultats académiques." : e.message));
    }, 250);
    return () => clearTimeout(t);
  }, [q]);

  async function open(id: number) {
    setError(null);
    try {
      setView(await apiFetch<HistoryView>(`/api/admin/academic/history?studentId=${id}`));
    } catch (e) {
      if (e instanceof ApiError) setError(e.message);
    }
  }

  return (
    <AdminShell>
      <PageHeader title="Historique des étudiants" subtitle="Consultez les résultats d'un étudiant sur toutes les années : semestres, rattrapage, moyenne annuelle et crédits. Les résultats non publiés sont signalés." />
      <ErrorBox message={error} />
      <label className="mt-6 block max-w-xl text-sm font-medium text-slate-700">Rechercher un étudiant (nom ou numéro)
        <input value={q} onChange={(e) => setQ(e.target.value)} className={inputCls} placeholder="Nom, prénom ou numéro" />
      </label>
      <ul className="mt-2 max-h-56 max-w-xl space-y-1 overflow-y-auto">
        {hits.map((h) => <li key={h.id}><button onClick={() => open(h.id)} className="w-full rounded-xl px-3 py-2 text-start text-sm hover:bg-slate-100">{h.name} <span className="text-slate-500">({h.number})</span></button></li>)}
      </ul>
      {view && (
        <section className="mt-6">
          <h2 className="mb-3 text-lg font-semibold text-slate-900">{view.name} <span className="font-normal text-slate-500">({view.number})</span></h2>
          <AcademicHistoryTable years={view.years} />
        </section>
      )}
    </AdminShell>
  );
}