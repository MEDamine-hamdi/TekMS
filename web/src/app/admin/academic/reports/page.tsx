"use client";

import { useEffect, useState } from "react";
import { AdminShell } from "@/components/AdminShell";
import { ErrorBox, PageHeader, inputCls, primaryBtn, smallBtn } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { ClassOption } from "@/lib/academic";
import { downloadFile, slug } from "@/lib/download";
import { ResultsView } from "@/lib/results";

const REPORTS = [
  { type: "class-grades", label: "Relevé des notes de la classe", hint: "Une ligne par étudiant : moyennes des paniers, moyenne du semestre, crédits, statut." },
  { type: "baskets", label: "Validation des paniers", hint: "Pour chaque panier : moyenne de la classe, validés, non validés, en attente." },
  { type: "retake-eligibility", label: "Étudiants éligibles au rattrapage", hint: "Les matières à repasser par étudiant, avec le motif." },
  { type: "final", label: "Rapport final des examens", hint: "Moyennes avant et après le rattrapage, avec les notes de chaque matière repassée." },
  { type: "deliberation", label: "Procès-verbal de délibération", hint: "Étapes de la délibération, résultats, journal et signatures. Semestre ou année." },
];

export default function AdminReportsPage() {
  const [classes, setClasses] = useState<ClassOption[]>([]);
  const [classId, setClassId] = useState("");
  const [semester, setSemester] = useState("S1");
  const [students, setStudents] = useState<{ id: number; name: string; number: string }[]>([]);
  const [studentId, setStudentId] = useState("");
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    apiFetch<ClassOption[]>("/api/admin/academic/classes").then(setClasses).catch((e) => e instanceof ApiError && e.status !== 401 && setError(e.message));
  }, []);

  useEffect(() => {
    setStudents([]);
    setStudentId("");
    if (!classId) return;
    Promise.all(["S1", "S2"].map((s) => apiFetch<ResultsView>(`/api/admin/academic/results?classId=${classId}&semester=${s}`).catch(() => null))).then((views) => {
      const map = new Map<number, { id: number; name: string; number: string }>();
      views.forEach((v) => v?.rows.forEach((r) => map.set(r.studentId, { id: r.studentId, name: r.name, number: r.number })));
      setStudents(Array.from(map.values()).sort((a, b) => a.name.localeCompare(b.name)));
    });
  }, [classId]);

  const cls = classes.find((c) => String(c.id) === classId);

  async function get(key: string, path: string, filename: string) {
    setBusy(key);
    setError(null);
    try {
      await downloadFile(path, filename);
    } catch (e) {
      setError(e instanceof ApiError && e.status === 409 ? "Rien à imprimer pour ce choix : calculez d'abord les résultats (ou clôturez la session de rattrapage)." : e instanceof ApiError && e.status === 403 ? "Vous n'avez pas la permission de gérer les résultats." : "Téléchargement impossible pour ce choix : vérifiez que les résultats existent.");
    } finally {
      setBusy(null);
    }
  }

  return (
    <AdminShell>
      <PageHeader title="Rapports et relevés" subtitle="Documents PDF de la classe. Tant que les résultats ne sont pas approuvés, le document porte le filigrane « PROVISOIRE »." />
      <ErrorBox message={error} />
      <div className="mt-6 grid gap-4 sm:grid-cols-3">
        <label className="block text-sm font-medium text-slate-700 sm:col-span-2">Classe
          <select value={classId} onChange={(e) => setClassId(e.target.value)} className={inputCls}><option value="">Choisir une classe...</option>{classes.map((c) => <option key={c.id} value={c.id}>{c.name} · {c.academicYear}</option>)}</select>
        </label>
        <label className="block text-sm font-medium text-slate-700">Période
          <select value={semester} onChange={(e) => setSemester(e.target.value)} className={inputCls}><option value="S1">Semestre 1</option><option value="S2">Semestre 2</option><option value="YEAR">Année (procès-verbal seulement)</option></select>
        </label>
      </div>

      {classId && cls && (
        <>
          <section className="mt-6 grid gap-4 lg:grid-cols-2">
            {REPORTS.map((r) => {
              const disabled = busy !== null || (semester === "YEAR" && r.type !== "deliberation");
              return (
                <article key={r.type} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
                  <h2 className="font-semibold text-slate-900">{r.label}</h2>
                  <p className="mt-1 text-sm text-slate-500">{r.hint}</p>
                  <button disabled={disabled} onClick={() => get(r.type, `/api/admin/academic/reports/${r.type}?classId=${classId}&semester=${semester}`, `${r.type}-${slug(cls.name)}-${semester.toLowerCase()}.pdf`)} className={`mt-4 ${primaryBtn}`}>{busy === r.type ? "Génération..." : "Télécharger le PDF"}</button>
                </article>
              );
            })}
          </section>

          <section className="mt-8 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
            <h2 className="font-semibold text-slate-900">Relevé de notes d&apos;un étudiant</h2>
            <p className="mt-1 text-sm text-slate-500">Semestres, annuel et crédits. Provisoire tant que tout n&apos;est pas publié.</p>
            <div className="mt-3 flex flex-wrap items-end gap-3">
              <label className="block min-w-64 flex-1 text-sm font-medium text-slate-700">Étudiant
                <select value={studentId} onChange={(e) => setStudentId(e.target.value)} className={inputCls}><option value="">Choisir...</option>{students.map((s) => <option key={s.id} value={s.id}>{s.name} ({s.number})</option>)}</select>
              </label>
              <button disabled={!studentId || busy !== null} onClick={() => get("transcript", `/api/admin/academic/transcript?classId=${classId}&studentId=${studentId}`, `releve-${studentId}-${slug(cls.academicYear)}.pdf`)} className={smallBtn}>{busy === "transcript" ? "Génération..." : "Télécharger le relevé"}</button>
            </div>
            {students.length === 0 && <p className="mt-3 text-sm text-slate-500">La liste apparaît quand les résultats d&apos;un semestre de cette classe ont été calculés.</p>}
          </section>
        </>
      )}
    </AdminShell>
  );
}