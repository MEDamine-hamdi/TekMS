"use client";

import { useCallback, useEffect, useState } from "react";
import { AdminShell } from "@/components/AdminShell";
import { Tabs } from "@/components/Tabs";
import { ErrorBox, PageHeader, inputCls, primaryBtn, smallBtn } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { ClassOption } from "@/lib/academic";
import { DECISION, ProgressionRow, ProgressionRules, ProgressionView, explainProgression } from "@/lib/progression";
import { ACTION_LABEL, AuditRow, PHASE, num, stamp } from "@/lib/results";

type Edit = { studentId: number; name: string; decision: string; reason: string };

export default function AdminProgressionPage() {
  const [classes, setClasses] = useState<ClassOption[]>([]);
  const [classId, setClassId] = useState("");
  const [tab, setTab] = useState("decisions");
  const [rules, setRules] = useState<ProgressionRules | null>(null);
  const [view, setView] = useState<ProgressionView | null>(null);
  const [audit, setAudit] = useState<AuditRow[]>([]);
  const [edit, setEdit] = useState<Edit | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);

  const fail = useCallback((e: unknown) => {
    if (e instanceof ApiError && e.status !== 401) setError(explainProgression(e.message, e.status));
  }, []);

  useEffect(() => {
    Promise.all([apiFetch<ClassOption[]>("/api/admin/academic/classes"), apiFetch<ProgressionRules>("/api/admin/academic/progression-rules")])
      .then(([c, r]) => {
        setClasses(c);
        setRules(r);
      })
      .catch(fail);
  }, [fail]);

  const load = useCallback(async () => {
    if (!classId) {
      setView(null);
      return;
    }
    try {
      const [v, a] = await Promise.all([
        apiFetch<ProgressionView>(`/api/admin/academic/progression?classId=${classId}`),
        apiFetch<AuditRow[]>(`/api/admin/academic/progression/audit?classId=${classId}`),
      ]);
      setView(v);
      setAudit(a);
      setError(null);
    } catch (e) {
      fail(e);
    }
  }, [classId, fail]);
  useEffect(() => {
    load();
  }, [load]);

  async function saveRules() {
    if (!rules) return;
    setError(null);
    setInfo(null);
    try {
      setRules(await apiFetch<ProgressionRules>("/api/admin/academic/progression-rules", { method: "PUT", body: JSON.stringify(rules) }));
      setInfo("Règles enregistrées : elles s'appliquent au prochain calcul.");
    } catch (e) {
      fail(e);
    }
  }

  async function act(path: string, body?: unknown, done?: string) {
    setBusy(true);
    setError(null);
    setInfo(null);
    try {
      await apiFetch(`/api/admin/academic/progression/${path}${path.includes("?") ? "&" : "?"}classId=${classId}`, { method: "POST", body: body ? JSON.stringify(body) : undefined });
      if (done) setInfo(done);
      await load();
    } catch (e) {
      fail(e);
    } finally {
      setBusy(false);
    }
  }
  function ask(path: string, label: string, done: string) {
    const reason = window.prompt(label);
    if (reason && reason.trim()) act(path, { reason: reason.trim() }, done);
  }

  async function saveEdit() {
    if (!edit) return;
    setError(null);
    try {
      await apiFetch<ProgressionRow>(`/api/admin/academic/progression/override?classId=${classId}&studentId=${edit.studentId}`, {
        method: "PUT",
        body: JSON.stringify({ decision: edit.decision, reason: edit.reason.trim() || null }),
      });
      setEdit(null);
      await load();
    } catch (e) {
      fail(e);
    }
  }

  const st = view?.status ?? null;
  const phase = st ? PHASE[st.status] : undefined;
  const field = "block text-sm font-medium text-slate-700";

  return (
    <AdminShell>
      <PageHeader title="Passage en année supérieure" subtitle="La décision de chaque étudiant (admis, conditionnel, redoublement) est proposée selon les règles de l'établissement à partir des résultats annuels approuvés, ajustée par le jury, puis délibérée et publiée." />
      <ErrorBox message={error} />
      {info && <p className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-700">{info}</p>}

      {rules && (
        <section className="mt-6 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <h2 className="text-lg font-semibold">Règles de passage de l&apos;établissement</h2>
          <p className="mt-1 text-sm text-slate-500">Une année validée donne toujours le passage. Pour une année non validée, vous choisissez si un passage conditionnel existe. Sans lui, c&apos;est le redoublement.</p>
          <div className="mt-4 grid gap-4 sm:grid-cols-3">
            <label className="flex items-center gap-3 text-sm font-medium text-slate-700 sm:col-span-3">
              <input type="checkbox" className="h-4 w-4 accent-blue-600" checked={rules.conditionalEnabled} onChange={(e) => setRules({ ...rules, conditionalEnabled: e.target.checked })} />
              Autoriser le passage conditionnel
            </label>
            <label className={field}>Crédits manquants au maximum
              <input type="number" min={0} max={300} disabled={!rules.conditionalEnabled} value={rules.maxMissingCredits} onChange={(e) => setRules({ ...rules, maxMissingCredits: Number(e.target.value) })} className={inputCls} />
            </label>
            <label className={field}>Moyenne annuelle minimale
              <input type="number" min={0} max={100} step="any" disabled={!rules.conditionalEnabled} value={rules.minAnnualAverage} onChange={(e) => setRules({ ...rules, minAnnualAverage: Number(e.target.value) })} className={inputCls} />
            </label>
          </div>
          <button onClick={saveRules} className={`mt-5 ${primaryBtn}`}>Enregistrer les règles</button>
        </section>
      )}

      <label className="mt-6 block max-w-xl text-sm font-medium text-slate-700">Classe
        <select value={classId} onChange={(e) => setClassId(e.target.value)} className={inputCls}>
          <option value="">Choisir une classe...</option>
          {classes.map((c) => <option key={c.id} value={c.id}>{c.name} · {c.academicYear}</option>)}
        </select>
      </label>

      {st && phase && (
        <section className="mt-6 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <span className={`rounded-full px-3 py-1 text-xs font-semibold ${phase.cls}`}>{phase.label}</span>
              <p className="mt-2 text-sm text-slate-600">{st.students} étudiants{st.calculatedAt ? ` · calculé le ${stamp(st.calculatedAt)} par ${st.calculatedBy}` : " · jamais calculé"}</p>
              {st.approvedAt && <p className="text-xs text-slate-500">Approuvé le {stamp(st.approvedAt)} par {st.approvedBy}</p>}
              {st.publishedAt && <p className="text-xs text-slate-500">Publié le {stamp(st.publishedAt)} par {st.publishedBy}</p>}
              {st.note && <p className="mt-1 text-sm text-amber-800">{st.note}</p>}
            </div>
            <div className="flex flex-wrap gap-2">
              {(st.status === "DRAFT" || st.status === "CALCULATED") && <button disabled={busy} onClick={() => act("calculate", undefined, "Décisions calculées.")} className={primaryBtn}>{st.status === "DRAFT" ? "Calculer" : "Recalculer"}</button>}
              {st.status === "CALCULATED" && <button disabled={busy} onClick={() => window.confirm("Soumettre les décisions de passage à la délibération ? Elles ne pourront plus être modifiées sans les rouvrir.") && act("submit", undefined, "Soumis à la délibération.")} className={smallBtn}>Soumettre à la délibération</button>}
              {st.status === "PENDING_DELIBERATION" && (
                <>
                  <button disabled={busy} onClick={() => act("approve", undefined, "Décisions approuvées.")} className={primaryBtn}>Approuver</button>
                  <button disabled={busy} onClick={() => ask("reject", "Motif du refus", "Décisions renvoyées au calcul.")} className={`${smallBtn} text-red-600`}>Refuser</button>
                </>
              )}
              {st.status === "APPROVED" && <button disabled={busy} onClick={() => window.confirm("Publier les décisions de passage ? Les étudiants seront prévenus.") && act("publish", undefined, "Décisions publiées : les étudiants sont prévenus.")} className={primaryBtn}>Publier aux étudiants</button>}
              {(st.status === "APPROVED" || st.status === "PUBLISHED") && <button disabled={busy} onClick={() => ask("reopen", "Motif de la réouverture (enregistré dans le journal)", "Décisions rouvertes.")} className={`${smallBtn} text-red-600`}>Rouvrir</button>}
            </div>
          </div>
        </section>
      )}

      {st && (
        <>
          <Tabs tabs={[{ key: "decisions", label: "Décisions" }, { key: "audit", label: "Journal" }]} active={tab} onChange={setTab} />
          {tab === "decisions" && (
            <div className="mt-4 overflow-x-auto rounded-2xl border border-slate-200 bg-white shadow-sm" data-keep-table>
              <table data-keep-table className="w-full text-left text-sm">
                <thead className="bg-slate-50 text-xs uppercase text-slate-500"><tr><th className="px-5 py-3">Étudiant</th><th className="px-5 py-3">Moyenne annuelle</th><th className="px-5 py-3">Crédits</th><th className="px-5 py-3">Décision</th><th className="px-5 py-3" /></tr></thead>
                <tbody className="divide-y divide-slate-100">
                  {(view?.rows.length ?? 0) === 0 && <tr><td colSpan={5} className="px-5 py-8 text-center text-slate-500">Aucune décision : les résultats annuels doivent être approuvés, puis cliquez sur « Calculer ».</td></tr>}
                  {view?.rows.map((r) => (
                    <tr key={r.studentId} className="align-top">
                      <td className="px-5 py-3 font-medium text-slate-900">{r.name}<span className="block text-xs font-normal text-slate-500">{r.number}</span></td>
                      <td className="px-5 py-3 text-slate-700">{num(r.annualAverage)}</td>
                      <td className="px-5 py-3 text-slate-700">{r.credits}/{r.creditsTotal}{r.missingCredits > 0 && <span className="block text-xs text-slate-500">{r.missingCredits} manquant(s)</span>}</td>
                      <td className="px-5 py-3">
                        <span className={`rounded-full px-3 py-1 text-xs font-semibold ${DECISION[r.finalDecision]?.cls ?? ""}`}>{DECISION[r.finalDecision]?.label ?? r.finalDecision}</span>
                        {r.overrideDecision && <span className="mt-1 block text-xs text-amber-700">Décision du jury ({r.overriddenBy}) : {r.overrideReason}. Proposé : {DECISION[r.proposed]?.label ?? r.proposed}</span>}
                        {!r.overrideDecision && r.explanation && <span className="mt-1 block text-xs text-slate-500">{r.explanation}</span>}
                      </td>
                      <td className="px-5 py-3">{st.status === "CALCULATED" && <button onClick={() => setEdit({ studentId: r.studentId, name: r.name, decision: r.overrideDecision ?? r.finalDecision, reason: "" })} className={smallBtn}>Modifier</button>}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          {tab === "audit" && (
            <div className="mt-4 space-y-2">
              {audit.length === 0 && <p className="rounded-2xl border border-slate-200 bg-white p-6 text-sm text-slate-500">Aucune opération enregistrée.</p>}
              {audit.map((a) => <div key={a.id} className="rounded-2xl border border-slate-200 bg-white px-5 py-3 text-sm"><span className="font-semibold text-slate-900">{ACTION_LABEL[a.action] ?? a.action}</span> · {a.actor} · <span className="text-slate-500">{stamp(a.at)}</span>{a.details && <span className="block text-slate-600">{a.details}</span>}</div>)}
            </div>
          )}
        </>
      )}

      {edit && (
        <div className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/40 p-4" onClick={() => setEdit(null)}>
          <div className="w-full max-w-md rounded-2xl bg-white p-6 shadow-2xl" onClick={(e) => e.stopPropagation()}>
            <h2 className="text-lg font-semibold text-slate-900">Décision du jury : {edit.name}</h2>
            <label className={`${field} mt-4`}>Décision
              <select value={edit.decision} onChange={(e) => setEdit({ ...edit, decision: e.target.value })} className={inputCls}>
                <option value="PROMOTED">Admis(e) en année supérieure</option>
                <option value="CONDITIONAL">Admis(e) conditionnellement</option>
                <option value="REPEAT">Redoublement</option>
                <option value="PROPOSED">Revenir à la décision proposée par les règles</option>
              </select>
            </label>
            <label className={`${field} mt-4`}>Motif (obligatoire, enregistré dans le journal)
              <textarea rows={3} maxLength={500} value={edit.reason} onChange={(e) => setEdit({ ...edit, reason: e.target.value })} className={inputCls} />
            </label>
            <div className="mt-5 flex gap-2">
              <button onClick={saveEdit} className={primaryBtn}>Enregistrer</button>
              <button onClick={() => setEdit(null)} className={smallBtn}>Annuler</button>
            </div>
          </div>
        </div>
      )}
    </AdminShell>
  );
}