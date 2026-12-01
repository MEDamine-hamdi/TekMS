"use client";

import { useCallback, useEffect, useState } from "react";
import { AdminShell } from "@/components/AdminShell";
import { ResultBreakdown } from "@/components/ResultBreakdown";
import { Tabs } from "@/components/Tabs";
import { ErrorBox, PageHeader, inputCls, primaryBtn, smallBtn, tableWrap, theadCls } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { ClassOption } from "@/lib/academic";
import { ACTION_LABEL, AnnualRow, AuditRow, Detail, PHASE, ResultsView, VERDICT, explainResults, num, stamp } from "@/lib/results";

export default function AdminResultsPage() {
  const [classes, setClasses] = useState<ClassOption[]>([]);
  const [classId, setClassId] = useState("");
  const [semester, setSemester] = useState("S1");
  const [tab, setTab] = useState("semester");
  const [view, setView] = useState<ResultsView | null>(null);
  const [annual, setAnnual] = useState<AnnualRow[]>([]);
  const [audit, setAudit] = useState<AuditRow[]>([]);
  const [detail, setDetail] = useState<Detail | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);

  useEffect(() => {
    apiFetch<ClassOption[]>("/api/admin/academic/classes").then(setClasses).catch((e) => e instanceof ApiError && e.status !== 401 && setError(explainResults(e.message, e.status)));
  }, []);

  const q = `classId=${classId}&semester=${semester}`;
  const load = useCallback(async () => {
    if (!classId) {
      setView(null);
      return;
    }
    try {
      const [v, a, h] = await Promise.all([
        apiFetch<ResultsView>(`/api/admin/academic/results?${q}`),
        apiFetch<AnnualRow[]>(`/api/admin/academic/results/annual?classId=${classId}`),
        apiFetch<AuditRow[]>(`/api/admin/academic/audit?${q}`),
      ]);
      setView(v);
      setAnnual(a);
      setAudit(h);
      setError(null);
    } catch (e) {
      if (e instanceof ApiError && e.status !== 401) setError(explainResults(e.message, e.status));
    }
  }, [classId, q]);
  useEffect(() => {
    load();
  }, [load]);

  async function act(path: string, body?: unknown, done?: string) {
    setBusy(true);
    setError(null);
    setInfo(null);
    try {
      await apiFetch(`/api/admin/academic/results/${path}?${q}`, { method: "POST", body: body ? JSON.stringify(body) : undefined });
      if (done) setInfo(done);
      await load();
    } catch (e) {
      if (e instanceof ApiError) setError(explainResults(e.message, e.status));
    } finally {
      setBusy(false);
    }
  }
  function ask(path: string, label: string, done: string) {
    const reason = window.prompt(label);
    if (reason && reason.trim()) act(path, { reason: reason.trim() }, done);
  }
  async function open(studentId: number) {
    try {
      setDetail(await apiFetch<Detail>(`/api/admin/academic/results/student?${q}&studentId=${studentId}`));
    } catch (e) {
      if (e instanceof ApiError) setError(explainResults(e.message, e.status));
    }
  }

  const st = view?.status;
  const phase = st ? PHASE[st.status] : null;
  const columns = view?.rows[0]?.baskets ?? [];

  return (
    <AdminShell>
      <PageHeader title="Résultats et délibération" subtitle="Calculez les moyennes, faites-les délibérer, puis publiez-les aux étudiants. Les notes des résultats en délibération, approuvés ou publiés sont protégées." />
      <ErrorBox message={error} />
      {info && <p className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-700">{info}</p>}

      <div className="mt-6 grid gap-4 sm:grid-cols-3">
        <label className="block text-sm font-medium text-slate-700 sm:col-span-2">Classe
          <select value={classId} onChange={(e) => setClassId(e.target.value)} className={inputCls}><option value="">Choisir une classe...</option>{classes.map((c) => <option key={c.id} value={c.id}>{c.name} · {c.academicYear}</option>)}</select>
        </label>
        <label className="block text-sm font-medium text-slate-700">Semestre<select value={semester} onChange={(e) => setSemester(e.target.value)} className={inputCls}><option value="S1">Semestre 1</option><option value="S2">Semestre 2</option></select></label>
      </div>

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
              {(st.status === "DRAFT" || st.status === "CALCULATED") && <button disabled={busy} onClick={() => act("calculate", undefined, "Résultats calculés.")} className={primaryBtn}>{st.status === "DRAFT" ? "Calculer" : "Recalculer"}</button>}
              {st.status === "CALCULATED" && <button disabled={busy} onClick={() => window.confirm("Soumettre ces résultats à la délibération ? Les notes concernées seront protégées.") && act("submit", undefined, "Soumis à la délibération.")} className={smallBtn}>Soumettre à la délibération</button>}
              {st.status === "PENDING_DELIBERATION" && <><button disabled={busy} onClick={() => act("approve", undefined, "Résultats approuvés.")} className={primaryBtn}>Approuver</button><button disabled={busy} onClick={() => ask("reject", "Motif du refus", "Résultats renvoyés au calcul.")} className={`${smallBtn} text-red-600`}>Refuser</button></>}
              {st.status === "APPROVED" && <button disabled={busy} onClick={() => window.confirm("Publier ces résultats ? Les étudiants seront prévenus et pourront les consulter.") && act("publish", undefined, "Résultats publiés : les étudiants sont prévenus.")} className={primaryBtn}>Publier aux étudiants</button>}
              {(st.status === "APPROVED" || st.status === "PUBLISHED") && <button disabled={busy} onClick={() => ask("reopen", "Motif de la réouverture (enregistré dans le journal)", "Résultats rouverts.")} className={`${smallBtn} text-red-600`}>Rouvrir</button>}
            </div>
          </div>
        </section>
      )}

      {st && (
        <>
          <Tabs tabs={[{ key: "semester", label: "Semestre" }, { key: "annual", label: "Année" }, { key: "audit", label: "Journal" }]} active={tab} onChange={setTab} />
          {tab === "semester" && (
            <div className={tableWrap}>
              <table className="w-full text-left text-sm">
                <thead className={theadCls}><tr><th className="px-5 py-3">Étudiant</th>{columns.map((c) => <th key={c.id} className="px-5 py-3">{c.name}</th>)}<th className="px-5 py-3">Moyenne</th><th className="px-5 py-3">Crédits</th><th className="px-5 py-3">Statut</th></tr></thead>
                <tbody className="divide-y divide-slate-100">
                  {(view?.rows.length ?? 0) === 0 && <tr><td colSpan={5 + columns.length} className="px-5 py-8 text-center text-slate-500">Aucun résultat : cliquez sur « Calculer ».</td></tr>}
                  {view?.rows.map((r) => (
                    <tr key={r.studentId} onClick={() => open(r.studentId)} className="cursor-pointer hover:bg-slate-50">
                      <td className="px-5 py-3 font-medium text-slate-900">{r.name}<span className="block text-xs font-normal text-slate-500">{r.number}</span></td>
                      {r.baskets.map((b) => <td key={b.id} className="px-5 py-3 text-slate-700">{b.average === null ? "-" : num(b.average)} <span className={`ms-1 rounded-full px-2 text-[11px] font-semibold ${VERDICT[b.status]?.cls ?? ""}`}>{VERDICT[b.status]?.label}</span></td>)}
                      <td className="px-5 py-3 font-semibold text-slate-900">{r.average === null ? "-" : num(r.average)}</td>
                      <td className="px-5 py-3 text-slate-700">{r.creditsObtained}/{r.creditsTotal}</td>
                      <td className="px-5 py-3"><span className={`rounded-full px-3 py-1 text-xs font-semibold ${VERDICT[r.status]?.cls ?? ""}`}>{VERDICT[r.status]?.label ?? r.status}</span></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          {tab === "annual" && (
            <div className={tableWrap}>
              <table className="w-full text-left text-sm">
                <thead className={theadCls}><tr><th className="px-5 py-3">Étudiant</th><th className="px-5 py-3">Semestre 1</th><th className="px-5 py-3">Semestre 2</th><th className="px-5 py-3">Moyenne annuelle</th><th className="px-5 py-3">Crédits</th><th className="px-5 py-3">Statut</th></tr></thead>
                <tbody className="divide-y divide-slate-100">
                  {annual.length === 0 && <tr><td colSpan={6} className="px-5 py-8 text-center text-slate-500">Calculez au moins un semestre.</td></tr>}
                  {annual.map((r) => (
                    <tr key={r.studentId} title={r.formula}>
                      <td className="px-5 py-3 font-medium text-slate-900">{r.name}<span className="block text-xs font-normal text-slate-500">{r.number}</span></td>
                      <td className="px-5 py-3 text-slate-700">{num(r.s1)}</td><td className="px-5 py-3 text-slate-700">{num(r.s2)}</td>
                      <td className="px-5 py-3 font-semibold text-slate-900">{num(r.annual)}</td>
                      <td className="px-5 py-3 text-slate-700">{r.creditsObtained}/{r.creditsTotal}</td>
                      <td className="px-5 py-3"><span className={`rounded-full px-3 py-1 text-xs font-semibold ${VERDICT[r.status]?.cls ?? ""}`}>{VERDICT[r.status]?.label ?? r.status}</span></td>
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

      {detail && (
        <div className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/40 p-4" onClick={() => setDetail(null)}>
          <div className="max-h-[92vh] w-full max-w-3xl overflow-y-auto rounded-2xl bg-white p-6 shadow-2xl" onClick={(e) => e.stopPropagation()}>
            <div className="flex items-start justify-between gap-3"><div><h2 className="text-xl font-semibold">{detail.name}</h2><p className="text-sm text-slate-500">{detail.number} · {semester === "S1" ? "Semestre 1" : "Semestre 2"}</p></div><button onClick={() => setDetail(null)} className={smallBtn}>Fermer</button></div>
            <div className="mt-4"><ResultBreakdown result={detail.result} /></div>
          </div>
        </div>
      )}
    </AdminShell>
  );
}