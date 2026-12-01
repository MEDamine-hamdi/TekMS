"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import { AdminShell } from "@/components/AdminShell";
import { ResultBreakdown } from "@/components/ResultBreakdown";
import { Tabs } from "@/components/Tabs";
import { ErrorBox, PageHeader, inputCls, primaryBtn, smallBtn, tableWrap, theadCls } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { ClassOption } from "@/lib/academic";
import { COMPONENT_LABEL, ELIGIBILITY_LABEL, GRADE_STATUS, HISTORY_ACTION, HistoryRow, PARTICIPATION, POLICY_LABEL, ResultDetail, ResultRow, RetakeRules, SESSION_STATUS, SessionDetail, SessionView, explainRetake, hour, shortDay } from "@/lib/retakes";
import { VERDICT, num, stamp } from "@/lib/results";

type SlotDraft = { date: string; start: string; end: string; room: string; professorId: string };
const box = "rounded-2xl border border-slate-200 bg-white p-6 shadow-sm";
const field = "block text-sm font-medium text-slate-700";

export default function AdminRetakesPage() {
  const [classes, setClasses] = useState<ClassOption[]>([]);
  const [classId, setClassId] = useState("");
  const [semester, setSemester] = useState("S1");
  const [rules, setRules] = useState<RetakeRules | null>(null);
  const [cap, setCap] = useState("");
  const [max, setMax] = useState("");
  const [list, setList] = useState<SessionView[]>([]);
  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState({ name: "", type: "RETAKE", startDate: "", endDate: "", note: "" });
  const [openId, setOpenId] = useState<number | null>(null);
  const [detail, setDetail] = useState<SessionDetail | null>(null);
  const [tab, setTab] = useState("eligible");
  const [drafts, setDrafts] = useState<Record<number, SlotDraft>>({});
  const [history, setHistory] = useState<HistoryRow[]>([]);
  const [results, setResults] = useState<ResultRow[]>([]);
  const [resultDetail, setResultDetail] = useState<ResultDetail | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);

  const fail = (e: unknown) => {
    if (e instanceof ApiError && e.status !== 401) setError(explainRetake(e.message, e.status));
  };

  useEffect(() => {
    Promise.all([apiFetch<ClassOption[]>("/api/admin/academic/classes"), apiFetch<RetakeRules>("/api/admin/academic/retake-rules")])
      .then(([c, r]) => {
        setClasses(c);
        setRules(r);
        setCap(r.capGrade === null ? "" : String(r.capGrade));
        setMax(r.maxSubjects === null ? "" : String(r.maxSubjects));
      })
      .catch(fail);
  }, []);

  const loadList = useCallback(async () => {
    if (!classId) {
      setList([]);
      return;
    }
    try {
      setList(await apiFetch<SessionView[]>(`/api/admin/academic/sessions?classId=${classId}&semester=${semester}`));
    } catch (e) {
      fail(e);
    }
  }, [classId, semester]);
  useEffect(() => {
    loadList();
    setOpenId(null);
  }, [loadList]);

  const applyDetail = useCallback((d: SessionDetail) => {
    setDetail(d);
    const subjects = Array.from(new Map(d.entries.map((e) => [e.subjectId, e.subjectName])).keys());
    const next: Record<number, SlotDraft> = {};
    subjects.forEach((id) => {
      const s = d.slots.find((x) => x.subjectId === id);
      next[id] = s ? { date: s.date, start: hour(s.startTime), end: hour(s.endTime), room: s.room ?? "", professorId: s.professorId ? String(s.professorId) : "" } : { date: "", start: "09:00", end: "11:00", room: "", professorId: "" };
    });
    setDrafts(next);
  }, []);

  const loadDetail = useCallback(async (id: number) => {
    try {
      const [d, h, r] = await Promise.all([
        apiFetch<SessionDetail>(`/api/admin/academic/sessions/${id}`),
        apiFetch<HistoryRow[]>(`/api/admin/academic/sessions/${id}/history`),
        apiFetch<ResultRow[]>(`/api/admin/academic/sessions/${id}/results`),
      ]);
      applyDetail(d);
      setHistory(h);
      setResults(r);
    } catch (e) {
      fail(e);
    }
  }, [applyDetail]);
  useEffect(() => {
    if (openId) loadDetail(openId);
    else setDetail(null);
  }, [openId, loadDetail]);

  async function saveRules() {
    if (!rules) return;
    setError(null);
    setInfo(null);
    try {
      const r = await apiFetch<RetakeRules>("/api/admin/academic/retake-rules", { method: "PUT", body: JSON.stringify({ ...rules, capGrade: cap.trim() === "" ? null : Number(cap), maxSubjects: max.trim() === "" ? null : Number(max) }) });
      setRules(r);
      setInfo("Règles de rattrapage enregistrées.");
    } catch (e) {
      fail(e);
    }
  }

  async function createSession(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    try {
      const s = await apiFetch<SessionView>("/api/admin/academic/sessions", { method: "POST", body: JSON.stringify({ ...form, name: form.name.trim(), classId: Number(classId), semester, note: form.note.trim() || null }) });
      setShowForm(false);
      setForm({ name: "", type: "RETAKE", startDate: "", endDate: "", note: "" });
      await loadList();
      setOpenId(s.id);
    } catch (err) {
      fail(err);
    }
  }

  async function run(path: string, method: string, body: unknown, done?: string) {
    if (!openId) return;
    setBusy(true);
    setError(null);
    setInfo(null);
    try {
      const d = await apiFetch<SessionDetail | undefined>(`/api/admin/academic/sessions/${openId}/${path}`, { method, body: body ? JSON.stringify(body) : undefined });
      if (d && "session" in d) applyDetail(d);
      if (done) setInfo(done);
      await Promise.all([loadList(), loadDetail(openId)]);
    } catch (err) {
      fail(err);
    } finally {
      setBusy(false);
    }
  }
  async function other(path: string, method: string, body: unknown, done?: string) {
    setError(null);
    setInfo(null);
    try {
      await apiFetch(`/api/admin/academic/${path}`, { method, body: body ? JSON.stringify(body) : undefined });
      if (done) setInfo(done);
      if (openId) await Promise.all([loadList(), loadDetail(openId)]);
    } catch (err) {
      fail(err);
    }
  }
  function ask(label: string, fn: (reason: string) => void) {
    const reason = window.prompt(label);
    if (reason && reason.trim()) fn(reason.trim());
  }

  async function saveSlots() {
    const slots = Object.entries(drafts).filter(([, d]) => d.date && d.start && d.end).map(([id, d]) => ({ subjectId: Number(id), date: d.date, startTime: d.start, endTime: d.end, room: d.room.trim() || null, professorId: d.professorId ? Number(d.professorId) : null }));
    await run("slots", "PUT", { slots }, "Calendrier enregistré.");
  }
  async function openResult(studentId: number) {
    try {
      setResultDetail(await apiFetch<ResultDetail>(`/api/admin/academic/sessions/${openId}/results/${studentId}`));
    } catch (e) {
      fail(e);
    }
  }

  const s = detail?.session;
  const subjectIds = detail ? Array.from(new Map(detail.entries.map((e) => [e.subjectId, e.subjectName]))) : [];

  return (
    <AdminShell>
      <PageHeader title="Rattrapage" subtitle="Sessions de rattrapage : étudiants concernés, calendrier, saisie des notes par les professeurs, validation et résultats. Les notes d'origine ne sont jamais modifiées." />
      <ErrorBox message={error} />
      {info && <p className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-700">{info}</p>}

      {rules && (
        <section className={`mt-6 ${box}`}>
          <h2 className="text-lg font-semibold">Règles de rattrapage de l&apos;établissement</h2>
          <div className="mt-4 grid gap-4 sm:grid-cols-2">
            <label className={field}>Qui doit repasser ?<select value={rules.eligibility} onChange={(e) => setRules({ ...rules, eligibility: e.target.value })} className={inputCls}>{Object.entries(ELIGIBILITY_LABEL).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select></label>
            <label className={field}>Note qui compte<select value={rules.gradePolicy} onChange={(e) => setRules({ ...rules, gradePolicy: e.target.value })} className={inputCls}>{Object.entries(POLICY_LABEL).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select></label>
            <label className={field}>Évaluation remplacée par le rattrapage<select value={rules.component} onChange={(e) => setRules({ ...rules, component: e.target.value })} className={inputCls}>{Object.entries(COMPONENT_LABEL).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select></label>
            <label className={field}>Note maximale après rattrapage (vide = aucune)<input type="number" min={0} step="any" value={cap} onChange={(e) => setCap(e.target.value)} className={inputCls} /></label>
            <label className={field}>Nombre maximal de matières par étudiant (vide = illimité)<input type="number" min={1} max={50} value={max} onChange={(e) => setMax(e.target.value)} className={inputCls} /></label>
          </div>
          <button onClick={saveRules} className={`mt-5 ${primaryBtn}`}>Enregistrer les règles</button>
        </section>
      )}

      <div className="mt-6 grid gap-4 sm:grid-cols-3">
        <label className={`${field} sm:col-span-2`}>Classe<select value={classId} onChange={(e) => setClassId(e.target.value)} className={inputCls}><option value="">Choisir une classe...</option>{classes.map((c) => <option key={c.id} value={c.id}>{c.name} · {c.academicYear}</option>)}</select></label>
        <label className={field}>Semestre<select value={semester} onChange={(e) => setSemester(e.target.value)} className={inputCls}><option value="S1">Semestre 1</option><option value="S2">Semestre 2</option></select></label>
      </div>

      {classId && (
        <section className="mt-6">
          <div className="flex items-center justify-between"><h2 className="text-lg font-semibold">Sessions</h2><button onClick={() => setShowForm((v) => !v)} className={primaryBtn}>{showForm ? "Fermer" : "+ Nouvelle session"}</button></div>
          {showForm && (
            <form onSubmit={createSession} className={`mt-4 ${box}`}>
              <div className="grid gap-4 sm:grid-cols-2">
                <label className={`${field} sm:col-span-2`}>Nom<input required maxLength={150} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} placeholder="Session de rattrapage - Semestre 1" className={inputCls} /></label>
                <label className={field}>Type<select value={form.type} onChange={(e) => setForm({ ...form, type: e.target.value })} className={inputCls}><option value="RETAKE">Session de rattrapage</option><option value="MAIN">Session principale</option></select></label>
                <label className={field}>Note (facultatif)<input maxLength={500} value={form.note} onChange={(e) => setForm({ ...form, note: e.target.value })} className={inputCls} /></label>
                <label className={field}>Du<input required type="date" value={form.startDate} onChange={(e) => setForm({ ...form, startDate: e.target.value })} className={inputCls} /></label>
                <label className={field}>Au<input required type="date" min={form.startDate || undefined} value={form.endDate} onChange={(e) => setForm({ ...form, endDate: e.target.value })} className={inputCls} /></label>
              </div>
              <button type="submit" className={`mt-5 ${primaryBtn}`}>Créer la session</button>
            </form>
          )}
          <div className="mt-4 space-y-3">
            {list.length === 0 && <p className="rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Aucune session pour cette classe et ce semestre.</p>}
            {list.map((x) => (
              <button key={x.id} onClick={() => { setOpenId(x.id); setTab("eligible"); }} className="flex w-full flex-wrap items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white p-5 text-start shadow-sm transition hover:border-blue-300">
                <div><p className="font-semibold text-slate-900">{x.name}</p><p className="text-sm text-slate-600">{x.type === "RETAKE" ? "Rattrapage" : "Session principale"} · {shortDay(x.startDate)} au {shortDay(x.endDate)} · {x.entries} étudiant(s)/matière(s)</p></div>
                <span className={`rounded-full px-3 py-1 text-xs font-semibold ${SESSION_STATUS[x.status]?.cls ?? ""}`}>{SESSION_STATUS[x.status]?.label ?? x.status}</span>
              </button>
            ))}
          </div>
        </section>
      )}

      {detail && s && (
        <div className="fixed inset-0 z-40 flex items-start justify-center overflow-y-auto bg-slate-900/40 p-4" onClick={() => setOpenId(null)}>
          <div className="my-4 w-full max-w-5xl rounded-2xl bg-white p-6 shadow-2xl" onClick={(e) => e.stopPropagation()}>
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div><h2 className="text-xl font-semibold text-slate-900">{s.name}</h2><p className="text-sm text-slate-500">{s.className} · {s.semester === "S1" ? "Semestre 1" : "Semestre 2"} · {shortDay(s.startDate)} au {shortDay(s.endDate)}</p><span className={`mt-2 inline-block rounded-full px-3 py-1 text-xs font-semibold ${SESSION_STATUS[s.status]?.cls ?? ""}`}>{SESSION_STATUS[s.status]?.label ?? s.status}</span></div>
              <button onClick={() => setOpenId(null)} className={smallBtn}>Fermer</button>
            </div>
            <ErrorBox message={error} />
            {s.type === "RETAKE" ? (
              <div className="mt-4 flex flex-wrap gap-2">
                {(s.status === "DRAFT" || s.status === "SCHEDULED") && <button disabled={busy} onClick={() => run("generate", "POST", undefined, "Liste des étudiants concernés mise à jour.")} className={smallBtn}>Générer / actualiser la liste</button>}
                {s.status === "DRAFT" && <button disabled={busy} onClick={() => window.confirm("Publier le calendrier ? Les étudiants et les professeurs seront prévenus.") && run("publish", "POST", undefined, "Calendrier publié : étudiants et professeurs prévenus.")} className={primaryBtn}>Publier le calendrier</button>}
                {s.status === "SCHEDULED" && <button disabled={busy} onClick={() => window.confirm("Clôturer la session et recalculer les résultats avec les notes de rattrapage ?") && run("close", "POST", undefined, "Session clôturée : résultats recalculés.")} className={primaryBtn}>Clôturer et calculer</button>}
                {s.status === "APPROVED" && <button disabled={busy} onClick={() => window.confirm("Publier les résultats aux étudiants ?") && run("publish-results", "POST", undefined, "Résultats publiés : les étudiants sont prévenus.")} className={primaryBtn}>Publier les résultats</button>}
                {s.status === "COMPLETED" && <button disabled={busy} onClick={() => window.confirm("Soumettre les résultats du rattrapage à la délibération ?") && run("submit-results", "POST", undefined, "Résultats soumis à la délibération.")} className={primaryBtn}>Soumettre à la délibération</button>}
                {s.status === "PENDING_DELIBERATION" && <><button disabled={busy} onClick={() => run("approve-results", "POST", undefined, "Résultats approuvés.")} className={primaryBtn}>Approuver</button><button disabled={busy} onClick={() => ask("Motif du refus", (r) => run("reject-results", "POST", { reason: r }, "Résultats renvoyés au calcul."))} className={`${smallBtn} text-red-600`}>Refuser</button></>}
                {(s.status === "COMPLETED" || s.status === "PENDING_DELIBERATION" || s.status === "APPROVED" || s.status === "PUBLISHED") && <button disabled={busy} onClick={() => ask("Motif de la réouverture (enregistré dans le journal)", (r) => run("reopen", "POST", { reason: r }, "Session rouverte."))} className={`${smallBtn} text-red-600`}>Rouvrir</button>}
                {s.status === "DRAFT" && <button disabled={busy} onClick={async () => { if (window.confirm("Supprimer cette session ?")) { await other(`sessions/${s.id}`, "DELETE", undefined); setOpenId(null); await loadList(); } }} className={`${smallBtn} text-red-600`}>Supprimer</button>}
              </div>
            ) : <p className="mt-4 rounded-xl bg-slate-50 px-4 py-3 text-sm text-slate-600">Session principale : elle sert à planifier la période d&apos;examens. Les rattrapages se gèrent dans une session de rattrapage.</p>}

            {s.type === "RETAKE" && (
              <>
                <Tabs tabs={[{ key: "eligible", label: `Étudiants (${s.entries})` }, { key: "schedule", label: "Calendrier" }, { key: "grades", label: `Notes (${s.validated}/${s.entries})` }, { key: "results", label: "Résultats" }, { key: "history", label: "Historique" }]} active={tab} onChange={setTab} />

                {tab === "eligible" && (
                  <div className={tableWrap}>
                    <table className="w-full text-left text-sm"><thead className={theadCls}><tr><th className="px-5 py-3">Étudiant</th><th className="px-5 py-3">Matière à repasser</th><th className="px-5 py-3">Moyenne d&apos;origine</th><th className="px-5 py-3">Motif</th><th className="px-5 py-3">Participation</th></tr></thead>
                      <tbody className="divide-y divide-slate-100">
                        {detail.entries.length === 0 && <tr><td colSpan={5} className="px-5 py-8 text-center text-slate-500">Aucun étudiant : cliquez sur « Générer la liste » (les résultats de la session principale doivent être approuvés).</td></tr>}
                        {detail.entries.map((e) => (
                          <tr key={e.id}><td className="px-5 py-3 font-medium text-slate-900">{e.studentName}<span className="block text-xs font-normal text-slate-500">{e.studentNumber}</span></td><td className="px-5 py-3 text-slate-700">{e.subjectName}</td><td className="px-5 py-3 text-slate-700">{num(e.originalAverage)}</td><td className="px-5 py-3 text-xs text-slate-500">{e.reason}</td>
                            <td className="px-5 py-3">{s.status === "SCHEDULED" ? <select value={e.participation} onChange={(ev) => other(`retakes/entries/${e.id}/participation`, "PUT", { participation: ev.target.value })} className="rounded-lg border border-slate-200 px-2 py-1 text-sm">{Object.entries(PARTICIPATION).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select> : PARTICIPATION[e.participation]}</td></tr>
                        ))}
                      </tbody></table>
                  </div>
                )}

                {tab === "schedule" && (
                  <div className="mt-4 space-y-3">
                    {subjectIds.length === 0 && <p className="rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Générez d&apos;abord la liste des étudiants.</p>}
                    {subjectIds.map(([id, name]) => {
                      const d = drafts[id];
                      const slot = detail.slots.find((x) => x.subjectId === id);
                      const options = detail.professors[String(id)] ?? [];
                      if (!d) return null;
                      return (
                        <div key={id} className="rounded-2xl border border-slate-200 p-4">
                          <p className="font-semibold text-slate-900">{name} <span className="font-normal text-slate-500">· {detail.entries.filter((e) => e.subjectId === id).length} étudiant(s)</span></p>
                          <div className="mt-3 grid gap-3 sm:grid-cols-5">
                            <label className={field}>Date<input type="date" min={s.startDate} max={s.endDate} value={d.date} onChange={(e) => setDrafts({ ...drafts, [id]: { ...d, date: e.target.value } })} className={inputCls} /></label>
                            <label className={field}>Début<input type="time" value={d.start} onChange={(e) => setDrafts({ ...drafts, [id]: { ...d, start: e.target.value } })} className={inputCls} /></label>
                            <label className={field}>Fin<input type="time" value={d.end} onChange={(e) => setDrafts({ ...drafts, [id]: { ...d, end: e.target.value } })} className={inputCls} /></label>
                            <label className={field}>Salle<input maxLength={100} value={d.room} onChange={(e) => setDrafts({ ...drafts, [id]: { ...d, room: e.target.value } })} className={inputCls} /></label>
                            <label className={field}>Professeur (saisie des notes)<select value={d.professorId} onChange={(e) => setDrafts({ ...drafts, [id]: { ...d, professorId: e.target.value } })} className={inputCls}><option value="">Non attribué</option>{options.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}</select></label>
                          </div>
                          {slot && (slot.submitted > 0) && s.status === "SCHEDULED" && (
                            <div className="mt-3 flex flex-wrap items-center gap-2 text-sm"><span className="text-slate-600">Notes soumises par {slot.professorName ?? "le professeur"} : {slot.submitted}/{slot.students}</span>
                              <button onClick={() => other(`retakes/slots/${slot.id}/validate`, "POST", undefined, "Notes validées.")} className={primaryBtn}>Valider les notes</button>
                              <button onClick={() => ask("Motif du renvoi (visible par le professeur)", (r) => other(`retakes/slots/${slot.id}/return`, "POST", { reason: r }, "Notes renvoyées au professeur."))} className={`${smallBtn} text-red-600`}>Renvoyer</button></div>
                          )}
                        </div>
                      );
                    })}
                    {subjectIds.length > 0 && (s.status === "DRAFT" || s.status === "SCHEDULED") && <button disabled={busy} onClick={saveSlots} className={primaryBtn}>Enregistrer le calendrier</button>}
                  </div>
                )}

                {tab === "grades" && (
                  <div className={tableWrap}>
                    <table className="w-full text-left text-sm"><thead className={theadCls}><tr><th className="px-5 py-3">Étudiant</th><th className="px-5 py-3">Matière</th><th className="px-5 py-3">Note d&apos;origine</th><th className="px-5 py-3">Rattrapage</th><th className="px-5 py-3">Note retenue</th><th className="px-5 py-3">État</th><th className="px-5 py-3" /></tr></thead>
                      <tbody className="divide-y divide-slate-100">
                        {detail.entries.map((e) => (
                          <tr key={e.id}><td className="px-5 py-3 font-medium text-slate-900">{e.studentName}</td><td className="px-5 py-3 text-slate-700">{e.subjectName}</td><td className="px-5 py-3 text-slate-700">{num(e.originalGrade)}</td>
                            <td className="px-5 py-3 text-slate-900">{e.participation === "ABSENT" ? "Absent" : e.grade === null ? "-" : num(e.grade)}{e.returnNote && <span className="block text-xs text-amber-700">Renvoyée : {e.returnNote}</span>}</td>
                            <td className="px-5 py-3 font-semibold text-slate-900">{e.finalGrade === null ? "-" : num(e.finalGrade)}</td>
                            <td className="px-5 py-3"><span className={`rounded-full px-3 py-1 text-xs font-semibold ${GRADE_STATUS[e.gradeStatus]?.cls ?? ""}`}>{GRADE_STATUS[e.gradeStatus]?.label}</span></td>
                            <td className="px-5 py-3">{s.status === "SCHEDULED" && <button onClick={() => { const g = window.prompt("Nouvelle note"); if (g === null || g.trim() === "") return; ask("Motif de la correction (enregistré dans l'historique)", (r) => other(`retakes/entries/${e.id}/grade`, "PUT", { grade: Number(g.replace(",", ".")), reason: r }, "Note corrigée.")); }} className={smallBtn}>Corriger</button>}</td></tr>
                        ))}
                      </tbody></table>
                  </div>
                )}

                {tab === "results" && (
                  <div className={tableWrap}>
                    <table className="w-full text-left text-sm"><thead className={theadCls}><tr><th className="px-5 py-3">Étudiant</th><th className="px-5 py-3">Avant le rattrapage</th><th className="px-5 py-3">Après le rattrapage</th><th className="px-5 py-3">Statut</th></tr></thead>
                      <tbody className="divide-y divide-slate-100">
                        {results.length === 0 && <tr><td colSpan={4} className="px-5 py-8 text-center text-slate-500">Les résultats apparaissent à la clôture de la session.</td></tr>}
                        {results.map((r) => (
                          <tr key={r.studentId} onClick={() => openResult(r.studentId)} className="cursor-pointer hover:bg-slate-50"><td className="px-5 py-3 font-medium text-slate-900">{r.name}<span className="block text-xs font-normal text-slate-500">{r.number}</span></td>
                            <td className="px-5 py-3 text-slate-700">{num(r.before)} <span className={`ms-1 rounded-full px-2 text-[11px] font-semibold ${VERDICT[r.beforeStatus ?? ""]?.cls ?? ""}`}>{VERDICT[r.beforeStatus ?? ""]?.label}</span></td>
                            <td className="px-5 py-3 font-semibold text-slate-900">{num(r.after)}</td>
                            <td className="px-5 py-3"><span className={`rounded-full px-3 py-1 text-xs font-semibold ${VERDICT[r.afterStatus]?.cls ?? ""}`}>{VERDICT[r.afterStatus]?.label ?? r.afterStatus}</span></td></tr>
                        ))}
                      </tbody></table>
                  </div>
                )}

                {tab === "history" && (
                  <div className="mt-4 space-y-2">
                    {history.length === 0 && <p className="rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Aucun changement de note.</p>}
                    {history.map((h) => <div key={h.id} className="rounded-2xl border border-slate-200 bg-white px-5 py-3 text-sm"><span className="font-semibold text-slate-900">{HISTORY_ACTION[h.action] ?? h.action}</span> · {h.student} · {h.subject}{(h.oldGrade !== null || h.newGrade !== null) && <span className="text-slate-600"> · {num(h.oldGrade)} → {num(h.newGrade)}</span>} · <span className="text-slate-500">{h.actor}, {stamp(h.at)}</span>{h.reason && <span className="block text-slate-600">{h.reason}</span>}</div>)}
                  </div>
                )}
              </>
            )}
          </div>
        </div>
      )}

      {resultDetail && (
        <div className="fixed inset-0 z-50 flex items-start justify-center overflow-y-auto bg-slate-900/50 p-4" onClick={() => setResultDetail(null)}>
          <div className="my-4 w-full max-w-5xl rounded-2xl bg-white p-6 shadow-2xl" onClick={(e) => e.stopPropagation()}>
            <div className="flex items-start justify-between gap-3"><div><h2 className="text-xl font-semibold">{resultDetail.name}</h2><p className="text-sm text-slate-500">{resultDetail.number}</p></div><button onClick={() => setResultDetail(null)} className={smallBtn}>Fermer</button></div>
            <div className="mt-3 space-y-1 text-sm text-slate-700">{resultDetail.entries.map((e) => <p key={e.id}>{e.subjectName} : origine {num(e.originalGrade)} · rattrapage {e.participation === "ABSENT" ? "absent" : num(e.grade)} · retenue {num(e.finalGrade)}</p>)}</div>
            <div className="mt-4 grid gap-6 xl:grid-cols-2"><div><h3 className="mb-2 font-semibold text-slate-800">Avant le rattrapage</h3><ResultBreakdown result={resultDetail.before} /></div><div><h3 className="mb-2 font-semibold text-slate-800">Après le rattrapage</h3><ResultBreakdown result={resultDetail.after} /></div></div>
          </div>
        </div>
      )}
    </AdminShell>
  );
}