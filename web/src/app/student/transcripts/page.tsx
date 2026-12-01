"use client";

import { useEffect, useState } from "react";
import { StudentShell } from "@/components/StudentShell";
import { ErrorBox, PageHeader, primaryBtn } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { downloadFile, slug } from "@/lib/download";

type Option = { classId: number; className: string; academicYear: string };

export default function StudentTranscriptsPage() {
  const [options, setOptions] = useState<Option[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    apiFetch<Option[]>("/api/student/transcript-classes").then(setOptions).catch((e) => e instanceof ApiError && e.status !== 401 && setError(e.message)).finally(() => setLoading(false));
  }, []);

  async function get(o: Option) {
    setBusy(o.classId);
    setError(null);
    try {
      await downloadFile(`/api/student/transcript?classId=${o.classId}`, `releve-notes-${slug(o.academicYear)}.pdf`);
    } catch {
      setError("Téléchargement impossible. Réessayez dans un instant.");
    } finally {
      setBusy(null);
    }
  }

  return (
    <StudentShell>
      <PageHeader title="Relevés de notes" subtitle="Votre relevé de notes officiel en PDF, avec les moyennes, les crédits et les validations publiés par l'administration." />
      <ErrorBox message={error} />
      {!loading && options.length === 0 && <p className="mt-6 rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Aucun relevé disponible pour le moment : il apparaît dès que vos résultats sont publiés.</p>}
      <div className="mt-6 space-y-3">
        {options.map((o) => (
          <article key={o.classId} className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
            <div><p className="font-semibold text-slate-900">{o.className}</p><p className="text-sm text-slate-500">Année universitaire {o.academicYear}</p></div>
            <button disabled={busy !== null} onClick={() => get(o)} className={primaryBtn}>{busy === o.classId ? "Génération..." : "Télécharger le relevé (PDF)"}</button>
          </article>
        ))}
      </div>
    </StudentShell>
  );
}