"use client";

import { FormEvent, useEffect, useRef, useState } from "react";
import { ProfessorShell } from "@/components/ProfessorShell";
import { ErrorBox, PageHeader, primaryBtn, smallBtn } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";

type Msg = { role: "user" | "assistant"; content: string };

const SUGGESTIONS = [
  "Quel est mon emploi du temps cette semaine ?",
  "Quels étudiants ont au moins 3 absences dans mes matières ?",
  "Quelle est la moyenne de mes étudiants par matière ?",
  "Quelles surveillances d'examens ai-je à venir ?",
  "Ai-je des tâches à faire ?",
  "Quels étudiants sont éliminés ?",
];

function explain(e: unknown): string {
  if (!(e instanceof ApiError)) return "Une erreur est survenue.";
  if (e.status === 503) return "Le service d'IA est momentanément indisponible. Réessayez dans un instant.";
  if (e.status === 429) return "Trop de questions : patientez quelques secondes.";
  return e.message;
}

export default function TeacherAssistantPage() {
  const [messages, setMessages] = useState<Msg[]>([]);
  const [input, setInput] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const end = useRef<HTMLDivElement>(null);

  useEffect(() => {
    end.current?.scrollIntoView({ block: "nearest" });
  }, [messages, busy]);

  async function ask(text: string) {
    const question = text.trim();
    if (!question || busy) return;
    setError(null);
    const history = messages.slice(-6);
    setMessages((m) => [...m, { role: "user", content: question }]);
    setInput("");
    setBusy(true);
    try {
      const r = await apiFetch<{ answer: string }>("/api/professor/assistant/ask", { method: "POST", body: JSON.stringify({ question, history }) });
      setMessages((m) => [...m, { role: "assistant", content: r.answer }]);
    } catch (e) {
      setError(explain(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <ProfessorShell>
      <PageHeader title="Assistant IA" subtitle="Posez vos questions sur votre emploi du temps, vos classes, vos étudiants (absences, notes), vos examens et vos tâches. L'assistant ne lit que vos données et ne modifie rien." />
      <div className="mt-6 flex min-h-[24rem] flex-col rounded-2xl border border-slate-200 bg-white shadow-sm">
        <div className="min-h-0 flex-1 space-y-4 overflow-y-auto p-4">
          {messages.length === 0 && (
            <div>
              <p className="text-sm text-slate-500">Par exemple :</p>
              <div className="mt-3 flex flex-wrap gap-2">
                {SUGGESTIONS.map((s) => <button key={s} onClick={() => ask(s)} className={smallBtn}>{s}</button>)}
              </div>
            </div>
          )}
          {messages.map((m, i) => (
            <div key={i} className={`flex ${m.role === "user" ? "justify-end" : "justify-start"}`}>
              <div className={`max-w-[85%] whitespace-pre-wrap rounded-2xl px-4 py-2.5 text-[15px] ${m.role === "user" ? "bg-blue-600 text-white" : "border border-slate-200 bg-slate-50 text-slate-800"}`}>{m.content}</div>
            </div>
          ))}
          {busy && (
            <div className="flex items-center gap-3 text-sm text-slate-500">
              <span className="inline-block h-5 w-5 animate-spin rounded-full border-2 border-slate-200 border-t-blue-600" />
              L&apos;assistant consulte vos données...
            </div>
          )}
          <div ref={end} />
        </div>
        <div className="border-t border-slate-200 p-3">
          <ErrorBox message={error} />
          <form onSubmit={(e: FormEvent<HTMLFormElement>) => { e.preventDefault(); ask(input); }} className="flex items-end gap-2">
            <textarea value={input} rows={1} maxLength={1500} onChange={(e) => setInput(e.target.value)}
              onKeyDown={(e) => { if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); ask(input); } }}
              placeholder="Votre question…" className="min-w-0 flex-1 resize-none rounded-xl border border-slate-200 px-4 py-2.5 text-[15px] focus:border-blue-500 focus:outline-none focus:ring-4 focus:ring-blue-100" />
            <button type="submit" disabled={busy || !input.trim()} className={primaryBtn}>Envoyer</button>
            {messages.length > 0 && <button type="button" onClick={() => { setMessages([]); setError(null); }} className={smallBtn}>Nouvelle conversation</button>}
          </form>
        </div>
      </div>
    </ProfessorShell>
  );
}