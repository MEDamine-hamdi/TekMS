"use client";

import { useEffect, useState } from "react";
import { AcademicHistoryTable } from "@/components/AcademicHistoryTable";
import { StudentShell } from "@/components/StudentShell";
import { ErrorBox, PageHeader } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { HistoryView } from "@/lib/history";

export default function StudentHistoryPage() {
  const [view, setView] = useState<HistoryView | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    apiFetch<HistoryView>("/api/student/history").then(setView).catch((e) => e instanceof ApiError && e.status !== 401 && setError(e.message));
  }, []);

  return (
    <StudentShell>
      <PageHeader title="Historique académique" subtitle="Tous vos résultats publiés, année après année : semestres (avec le rattrapage quand il y en a eu), moyenne annuelle et crédits." />
      <ErrorBox message={error} />
      <div className="mt-6">{view && <AcademicHistoryTable years={view.years} />}</div>
      <p className="mt-4 text-sm text-slate-500">Le détail du calcul est dans « Mes résultats » et « Résultats annuels ». Votre relevé officiel se télécharge dans « Relevés de notes ».</p>
    </StudentShell>
  );
}