"use client";

import { useCallback, useEffect, useState } from "react";
import { AdminShell } from "@/components/AdminShell";
import { ErrorBox, PageHeader, inputCls, primaryBtn, smallBtn } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { ClassOption } from "@/lib/academic";
import { AttendanceRules, AttendanceView, MODE_LABEL, explainAttendance } from "@/lib/attendanceRestriction";
import { SessionView } from "@/lib/retakes";

export default function AttendanceRulesPage() {
  const [mode, setMode] = useState("NONE");
  const [classes, setClasses] = useState<ClassOption[]>([]);
  const [classId, setClassId] = useState("");
  const [semester, setSemester] = useState("S1");
  const [sessions, setSessions] = useState<SessionView[]>([]);
  const [sessionId, setSessionId] = useState("");
  const [view, setView] = useState<AttendanceView | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);

  const fail = useCallback((e: unknown) => {
    if (e instanceof ApiError && e.status !== 401) setError(explainAttendance(e.message, e.status));
  }, []);

  useEffect(() => {
    Promise.all([apiFetch<AttendanceRules>("/api/admin/academic/attendance-rules"), apiFetch<ClassOption[]>("/api/admin/academic/classes")])
      .then(([r, c]) => {
        setMode(r.mode);
        setClasses(c);
      })
      .catch(fail);
  }, [fail]);

  useEffect(() => {
    setSessionId("");
    setView(null);
    if (!classId) {
      setSessions([]);
      return;
    }
    apiFetch<SessionView[]>(`/api/admin/academic/sessions?classId=${classId}&semester=${semester}`).then((s) => setSessions(s.filter((x) => x.type === "RETAKE"))).catch(fail);
  }, [classId, semester, fail]);

  const loadView = useCallback(async () => {
    if (!sessionId) {
      setView(null);
      return;
    }
    try {
      setView(await apiFetch<AttendanceView>(`/api/admin/academic/sessions/${sessionId}/attendance`));
    } catch (e) {
      fail(e);
    }
  }, [sessionId, fail]);
  useEffect(() => {
    loadView();
  }, [loadView]);

  async function saveMode() {
    setError(null);
    setInfo(null);
    try {
      const r = await apiFetch<AttendanceRules>("/api/admin/academic/attendance-rules", { method: "PUT", body: JSON.stringify({ mode }) });
      setMode(r.mode);
      setInfo("Règle enregistrée. Elle s'applique quand vous générez ou actualisez la liste d'une session de rattrapage.");
      await loadView();
    } catch (e) {
      fail(e);
    }
  }

  async function allow(id: number) {
    const reason = window.prompt("Motif pour autoriser cet étudiant à passer le rattrapage (enregistré dans le journal)");
    if (!reason || !reason.trim()) return;
    setError(null);
    setInfo(null);
    try {
      await apiFetch(`/api/admin/academic/attendance-exclusions/${id}/allow`, { method: "POST", body: JSON.stringify({ reason: reason.trim() }) });
      setInfo("Étudiant autorisé : il a été ajouté à la liste de la session.");
      await loadView();
    } catch (e) {
      fail(e);
    }
  }

  return (
    <AdminShell>
      <PageHeader title="Absences et rattrapage" subtitle="Choisissez si une élimination pour absences (seuils réglés dans « Seuil d'absences ») a un effet sur la convocation au rattrapage. Aucun étudiant n'est écarté sans que cette règle l'ait décidé." />
      <ErrorBox message={error} />
      {info && <p className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-700">{info}</p>}

      <section className="mt-6 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
        <h2 className="text-lg font-semibold">Règle de l&apos;établissement</h2>
        <div className="mt-4 space-y-3">
          {Object.entries(MODE_LABEL).map(([key, m]) => (
            <label key={key} className={`flex cursor-pointer items-start gap-3 rounded-xl border px-4 py-3 ${mode === key ? "border-blue-400 bg-blue-50" : "border-slate-200"}`}>
              <input type="radio" name="mode" className="mt-1 h-4 w-4 accent-blue-600" checked={mode === key} onChange={() => setMode(key)} />
              <span><span className="font-semibold text-slate-900">{m.label}</span><span className="block text-sm text-slate-600">{m.help}</span></span>
            </label>
          ))}
        </div>
        <button onClick={saveMode} className={`mt-5 ${primaryBtn}`}>Enregistrer la règle</button>
      </section>

      <h2 className="mt-8 text-lg font-semibold">Voir l&apos;effet sur une session de rattrapage</h2>
      <div className="mt-3 grid gap-4 sm:grid-cols-3">
        <label className="block text-sm font-medium text-slate-700 sm:col-span-2">Classe
          <select value={classId} onChange={(e) => setClassId(e.target.value)} className={inputCls}><option value="">Choisir une classe...</option>{classes.map((c) => <option key={c.id} value={c.id}>{c.name} · {c.academicYear}</option>)}</select>
        </label>
        <label className="block text-sm font-medium text-slate-700">Semestre
          <select value={semester} onChange={(e) => setSemester(e.target.value)} className={inputCls}><option value="S1">Semestre 1</option><option value="S2">Semestre 2</option></select>
        </label>
        <label className="block text-sm font-medium text-slate-700 sm:col-span-3">Session de rattrapage
          <select value={sessionId} onChange={(e) => setSessionId(e.target.value)} className={inputCls} disabled={sessions.length === 0}>
            <option value="">{sessions.length === 0 ? "Aucune session de rattrapage" : "Choisir..."}</option>
            {sessions.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
          </select>
        </label>
      </div>

      {view && (
        <div className="mt-6 space-y-6">
          {view.mode === "EXCLUDE" && (
            <section>
              <h3 className="font-semibold text-slate-900">Étudiants non convoqués à cause de leurs absences ({view.exclusions.length})</h3>
              <div className="mt-3 space-y-2">
                {view.exclusions.length === 0 && <p className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-500">Aucun. Si la règle vient d&apos;être activée, cliquez sur « Générer / actualiser la liste » dans la session.</p>}
                {view.exclusions.map((x) => (
                  <div key={x.id} className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white px-5 py-3 text-sm shadow-sm">
                    <span><span className="font-medium text-slate-900">{x.studentName}</span> ({x.studentNumber}) · {x.subjectName} · {x.absences} absences pour {x.maxAbsences} autorisées{x.overridden && <span className="block text-xs text-emerald-700">Autorisé par {x.overriddenBy} : {x.overrideReason}</span>}</span>
                    {!x.overridden && <button onClick={() => allow(x.id)} className={smallBtn}>Autoriser quand même</button>}
                  </div>
                ))}
              </div>
            </section>
          )}
          {view.mode !== "NONE" && (
            <section>
              <h3 className="font-semibold text-slate-900">Convoqués au rattrapage malgré une élimination pour absences ({view.flagged.length})</h3>
              <div className="mt-3 space-y-2">
                {view.flagged.length === 0 && <p className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-500">Aucun.</p>}
                {view.flagged.map((f) => <div key={`${f.studentId}-${f.subjectId}`} className="rounded-2xl border border-amber-200 bg-amber-50 px-5 py-3 text-sm text-slate-800"><span className="font-medium">{f.studentName}</span> ({f.studentNumber}) · {f.subjectName} · {f.absences} absences pour {f.maxAbsences} autorisées</div>)}
              </div>
            </section>
          )}
          {view.mode === "NONE" && <p className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-500">La règle est sur « Aucun effet » : les éliminations pour absences ne changent rien au rattrapage.</p>}
        </div>
      )}
    </AdminShell>
  );
}