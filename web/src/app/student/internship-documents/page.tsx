"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { StudentShell } from "@/components/StudentShell";
import { ErrorBox, PageHeader, primaryBtn, smallBtn } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { fetchBlobUrl } from "@/lib/blob";

type Doc = { id: number; kind: "ATTESTATION" | "REPORT"; status: "SUBMITTED" | "ACCEPTED" | "REJECTED"; fileName: string | null; submittedAt: string; reviewedBy: string | null; reviewedAt: string | null; reviewNote: string | null };
type Item = { internshipId: number; title: string; company: string | null; startDate: string | null; endDate: string | null; finished: boolean; documents: Doc[] };

const KINDS: { kind: "ATTESTATION" | "REPORT"; label: string; hint: string; accept: string }[] = [
  { kind: "ATTESTATION", label: "Attestation de stage", hint: "Signée et tamponnée par l'entreprise : PDF, PNG ou JPG, 10 Mo maximum.", accept: ".pdf,.png,.jpg,.jpeg" },
  { kind: "REPORT", label: "Rapport de stage", hint: "Version finale du rapport : PDF, 25 Mo maximum.", accept: ".pdf" },
];
const STATUS = {
  SUBMITTED: { label: "En attente de vérification", cls: "bg-amber-100 text-amber-800" },
  ACCEPTED: { label: "Accepté", cls: "bg-emerald-100 text-emerald-700" },
  REJECTED: { label: "Refusé : à renvoyer", cls: "bg-red-100 text-red-700" },
} as const;
const date = (iso: string | null) => (iso ? new Date(iso + "T12:00:00").toLocaleDateString(undefined, { day: "2-digit", month: "short", year: "numeric" }) : "-");

function explain(e: unknown): string {
  if (!(e instanceof ApiError)) return "Une erreur est survenue.";
  if (e.status === 400) return e.message.includes("report") ? "Le rapport doit être un PDF valide de 25 Mo maximum." : "L'attestation doit être un PDF, PNG ou JPG valide de 10 Mo maximum.";
  if (e.status === 409) return e.message.includes("finished") ? "Vous pourrez déposer ces documents une fois votre stage terminé." : "Ce document a déjà été accepté.";
  return e.message;
}

export default function StudentInternshipDocumentsPage() {
  const [items, setItems] = useState<Item[]>([]);
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);
  const picker = useRef<HTMLInputElement>(null);
  const target = useRef<{ id: number; kind: string } | null>(null);

  const load = useCallback(async () => {
    try {
      setItems(await apiFetch<Item[]>("/api/student/internship-documents"));
    } catch (e) {
      if (e instanceof ApiError && e.status !== 401) setError(explain(e));
    }
  }, []);
  useEffect(() => {
    load();
  }, [load]);

  async function upload(file: File | undefined) {
    const t = target.current;
    if (!file || !t) return;
    setBusy(`${t.id}-${t.kind}`);
    setError(null);
    setInfo(null);
    try {
      const fd = new FormData();
      fd.append("kind", t.kind);
      fd.append("file", file);
      await apiFetch(`/api/student/internships/${t.id}/documents`, { method: "POST", body: fd });
      setInfo("Document envoyé : un agent va le vérifier.");
      await load();
    } catch (e) {
      setError(explain(e));
    } finally {
      setBusy(null);
      if (picker.current) picker.current.value = "";
    }
  }

  async function open(id: number) {
    try {
      const url = await fetchBlobUrl(`/api/student/internship-documents/${id}/file`);
      window.open(url, "_blank", "noopener");
      setTimeout(() => URL.revokeObjectURL(url), 60000);
    } catch {
      setError("Ouverture impossible.");
    }
  }

  return (
    <StudentShell>
      <PageHeader title="Documents de stage" subtitle="Une fois votre stage terminé, déposez votre attestation de stage et votre rapport de stage. Un agent de l'administration les vérifie." />
      <ErrorBox message={error} />
      {info && <p className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-700">{info}</p>}
      <input ref={picker} type="file" hidden onChange={(e) => upload(e.target.files?.[0])} />
      <div className="mt-6 space-y-5">
        {items.length === 0 && <p className="rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Aucun stage enregistré pour le moment.</p>}
        {items.map((i) => (
          <section key={i.internshipId} className="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
            <h2 className="text-lg font-semibold">{i.title}</h2>
            <p className="text-sm text-slate-500">{[i.company, `${date(i.startDate)} - ${date(i.endDate)}`].filter(Boolean).join(" · ")}</p>
            {!i.finished && <p className="mt-3 rounded-xl bg-slate-50 px-4 py-3 text-sm text-slate-600">Ce stage n&apos;est pas encore terminé : vous pourrez déposer vos documents à partir du {date(i.endDate)}.</p>}
            <div className="mt-4 grid gap-4 md:grid-cols-2">
              {KINDS.map((k) => {
                const d = i.documents.find((x) => x.kind === k.kind);
                const key = `${i.internshipId}-${k.kind}`;
                return (
                  <div key={k.kind} className="rounded-xl border border-slate-200 p-4">
                    <p className="font-semibold text-slate-900">{k.label}</p>
                    <p className="mt-1 text-xs text-slate-500">{k.hint}</p>
                    {d ? (
                      <div className="mt-3 space-y-2">
                        <span className={`inline-block rounded-full px-3 py-1 text-xs font-semibold ${STATUS[d.status].cls}`}>{STATUS[d.status].label}</span>
                        <p className="truncate text-xs text-slate-500">{d.fileName}</p>
                        {d.reviewNote && <p className="rounded-xl bg-slate-50 px-3 py-2 text-sm text-slate-700">{d.status === "REJECTED" ? "Motif : " : "Note : "}{d.reviewNote}</p>}
                        <div className="flex flex-wrap gap-2">
                          <button onClick={() => open(d.id)} className={smallBtn}>Ouvrir</button>
                        </div>
                      </div>
                    ) : <p className="mt-3 text-sm text-slate-400">Pas encore déposé.</p>}
                    {i.finished && (!d || d.status !== "ACCEPTED") && (
                      <button disabled={busy === key} onClick={() => { target.current = { id: i.internshipId, kind: k.kind }; if (picker.current) { picker.current.accept = k.accept; picker.current.click(); } }} className={`mt-3 ${d ? smallBtn : primaryBtn}`}>
                        {busy === key ? "Envoi..." : d ? "Remplacer" : "Déposer le document"}
                      </button>
                    )}
                  </div>
                );
              })}
            </div>
          </section>
        ))}
      </div>
    </StudentShell>
  );
}