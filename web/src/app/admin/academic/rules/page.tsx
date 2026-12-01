"use client";

import { useCallback, useEffect, useState } from "react";
import { AdminShell } from "@/components/AdminShell";
import { ErrorBox, PageHeader, inputCls, primaryBtn, smallBtn } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { ClassOption, EVAL_TYPES, Rules, WeightsView, explain } from "@/lib/academic";

const num = (v: string) => (v === "" ? 0 : Number(v));

export default function AcademicRulesPage() {
  const [rules, setRules] = useState<Rules | null>(null);
  const [floor, setFloor] = useState("");
  const [weights, setWeights] = useState<WeightsView | null>(null);
  const [subjects, setSubjects] = useState<{ id: number; name: string; code: string }[]>([]);
  const [target, setTarget] = useState("");
  const [edit, setEdit] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const [r, w, c] = await Promise.all([apiFetch<Rules>("/api/admin/academic/rules"), apiFetch<WeightsView>("/api/admin/academic/weights"), apiFetch<ClassOption[]>("/api/admin/academic/classes")]);
      setRules(r);
      setFloor(r.basketFloor === null ? "" : String(r.basketFloor));
      setWeights(w);
      const map = new Map<number, { id: number; name: string; code: string }>();
      c.forEach((x) => x.subjects.forEach((s) => map.set(s.id, s)));
      setSubjects(Array.from(map.values()).sort((a, b) => a.name.localeCompare(b.name)));
      setError(null);
    } catch (e) {
      if (e instanceof ApiError && e.status !== 401) setError(explain(e.message, e.status));
    }
  }, []);
  useEffect(() => {
    load();
  }, [load]);

  // the weights being edited: the default ones or those of one subject
  useEffect(() => {
    if (!weights) return;
    const source = target ? weights.subjects.find((s) => String(s.subjectId) === target)?.weights ?? weights.defaults : weights.defaults;
    setEdit(Object.fromEntries(EVAL_TYPES.map((t) => [t.type, String(source.find((w) => w.evaluationType === t.type)?.weight ?? 0)])));
  }, [weights, target]);

  function set<K extends keyof Rules>(key: K, value: Rules[K]) {
    setRules((r) => (r ? { ...r, [key]: value } : r));
  }

  async function saveRules() {
    if (!rules) return;
    setError(null);
    setInfo(null);
    try {
      const saved = await apiFetch<Rules>("/api/admin/academic/rules", { method: "PUT", body: JSON.stringify({ ...rules, basketFloor: floor.trim() === "" ? null : Number(floor) }) });
      setRules(saved);
      setInfo("Règles enregistrées : elles s'appliquent aux prochains calculs.");
    } catch (e) {
      if (e instanceof ApiError) setError(explain(e.message, e.status));
    }
  }

  async function saveWeights() {
    setError(null);
    setInfo(null);
    try {
      const w = await apiFetch<WeightsView>("/api/admin/academic/weights", { method: "PUT", body: JSON.stringify({ subjectId: target ? Number(target) : null, weights: EVAL_TYPES.map((t) => ({ evaluationType: t.type, weight: num(edit[t.type] ?? "") })) }) });
      setWeights(w);
      setInfo(target ? "Pondérations de la matière enregistrées." : "Pondérations par défaut enregistrées.");
    } catch (e) {
      if (e instanceof ApiError) setError(explain(e.message, e.status));
    }
  }

  async function clear(subjectId: number) {
    try {
      setWeights(await apiFetch<WeightsView>(`/api/admin/academic/weights/${subjectId}`, { method: "DELETE" }));
      if (target === String(subjectId)) setTarget("");
    } catch (e) {
      if (e instanceof ApiError) setError(explain(e.message, e.status));
    }
  }

  const field = "block text-sm font-medium text-slate-700";
  const box = "rounded-2xl border border-slate-200 bg-white p-6 shadow-sm";

  return (
    <AdminShell>
      <PageHeader title="Règles académiques" subtitle="Les règles de calcul et de validation de votre établissement. Rien n'est imposé : chaque établissement définit les siennes." />
      <ErrorBox message={error} />
      {info && <p className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-700">{info}</p>}

      {rules && (
        <div className="mt-6 space-y-6">
          <section className={box}>
            <h2 className="text-lg font-semibold">Barème et seuils de validation</h2>
            <div className="mt-4 grid gap-4 sm:grid-cols-3">
              <label className={field}>Barème (note maximale)<input type="number" min={1} max={100} step="any" value={rules.gradingScale} onChange={(e) => set("gradingScale", num(e.target.value))} className={inputCls} /></label>
              <label className={field}>Seuil de validation d&apos;un panier<input type="number" min={0} step="any" value={rules.basketThreshold} onChange={(e) => set("basketThreshold", num(e.target.value))} className={inputCls} /></label>
              <label className={field}>Seuil de validation d&apos;une matière<input type="number" min={0} step="any" value={rules.subjectThreshold} onChange={(e) => set("subjectThreshold", num(e.target.value))} className={inputCls} /></label>
              <label className={field}>Seuil de validation du semestre<input type="number" min={0} step="any" value={rules.semesterThreshold} onChange={(e) => set("semesterThreshold", num(e.target.value))} className={inputCls} /></label>
              <label className={field}>Seuil de validation de l&apos;année<input type="number" min={0} step="any" value={rules.annualThreshold} onChange={(e) => set("annualThreshold", num(e.target.value))} className={inputCls} /></label>
              <label className={field}>Décimales affichées et comparées<input type="number" min={0} max={4} value={rules.decimals} onChange={(e) => set("decimals", num(e.target.value))} className={inputCls} /></label>
            </div>
          </section>

          <section className={box}>
            <h2 className="text-lg font-semibold">Méthodes de calcul</h2>
            <div className="mt-4 grid gap-4 sm:grid-cols-2">
              <label className={field}>Moyenne du semestre
                <select value={rules.semesterMethod} onChange={(e) => set("semesterMethod", e.target.value)} className={inputCls}><option value="COEFFICIENT">Par coefficients</option><option value="CREDIT">Par crédits</option></select>
              </label>
              <label className={field}>Moyenne annuelle
                <select value={rules.annualMethod} onChange={(e) => set("annualMethod", e.target.value)} className={inputCls}><option value="EQUAL">Moyenne égale des deux semestres</option><option value="CREDIT">Pondérée par les crédits de chaque semestre</option><option value="CUSTOM">Pondération personnalisée</option></select>
              </label>
              {rules.annualMethod === "CUSTOM" && (
                <>
                  <label className={field}>Poids du semestre 1<input type="number" min={0} step="any" value={rules.annualWeightS1} onChange={(e) => set("annualWeightS1", num(e.target.value))} className={inputCls} /></label>
                  <label className={field}>Poids du semestre 2<input type="number" min={0} step="any" value={rules.annualWeightS2} onChange={(e) => set("annualWeightS2", num(e.target.value))} className={inputCls} /></label>
                </>
              )}
              <label className={field}>Crédits obtenus
                <select value={rules.creditRule} onChange={(e) => set("creditRule", e.target.value)} className={inputCls}><option value="BASKET_VALIDATED">Tous les crédits d&apos;un panier validé</option><option value="SUBJECT_THRESHOLD">Les crédits des matières au-dessus du seuil de matière</option><option value="SEMESTER_VALIDATED">Tous les crédits si le semestre est validé</option></select>
              </label>
              <label className={field}>Évaluation manquante
                <select value={rules.missingGradePolicy} onChange={(e) => set("missingGradePolicy", e.target.value)} className={inputCls}><option value="PENDING">La matière reste en attente</option><option value="ZERO">L&apos;évaluation manquante compte pour 0</option></select>
              </label>
              <label className="flex items-center gap-3 text-sm font-medium text-slate-700 sm:col-span-2"><input type="checkbox" className="h-4 w-4 accent-blue-600" checked={rules.allowSubjectInSeveralBaskets} onChange={(e) => set("allowSubjectInSeveralBaskets", e.target.checked)} />Autoriser une même matière dans plusieurs paniers d&apos;une classe</label>
            </div>
          </section>

          <section className={box}>
            <h2 className="text-lg font-semibold">Compensation</h2>
            <p className="mt-1 text-sm text-slate-500">La compensation permet à une bonne moyenne d&apos;en rattraper une plus faible.</p>
            <div className="mt-4 grid gap-4 sm:grid-cols-2">
              <label className="flex items-center gap-3 text-sm font-medium text-slate-700"><input type="checkbox" className="h-4 w-4 accent-blue-600" checked={rules.compensationBetweenBaskets} onChange={(e) => set("compensationBetweenBaskets", e.target.checked)} />Compensation entre les paniers d&apos;un semestre</label>
              <label className={field}>Moyenne plancher d&apos;un panier (au-dessous, pas de compensation)<input type="number" min={0} step="any" placeholder="aucune" value={floor} onChange={(e) => setFloor(e.target.value)} className={inputCls} /></label>
              <label className="flex items-center gap-3 text-sm font-medium text-slate-700"><input type="checkbox" className="h-4 w-4 accent-blue-600" checked={rules.compensationBetweenSemesters} onChange={(e) => set("compensationBetweenSemesters", e.target.checked)} />Compensation entre les deux semestres</label>
            </div>
            <button onClick={saveRules} className={`mt-6 ${primaryBtn}`}>Enregistrer les règles</button>
          </section>

          <section className={box}>
            <h2 className="text-lg font-semibold">Pondération des évaluations</h2>
            <p className="mt-1 text-sm text-slate-500">Poids de chaque type d&apos;évaluation dans la moyenne d&apos;une matière. Un poids à 0 exclut le type. Sans configuration, les types présents comptent à égalité.</p>
            <label className={`${field} mt-4 max-w-md`}>Pour
              <select value={target} onChange={(e) => setTarget(e.target.value)} className={inputCls}><option value="">Toutes les matières (par défaut)</option>{subjects.map((s) => <option key={s.id} value={s.id}>{s.name} ({s.code})</option>)}</select>
            </label>
            <div className="mt-4 grid gap-4 sm:grid-cols-5">
              {EVAL_TYPES.map((t) => <label key={t.type} className={field}>{t.label}<input type="number" min={0} step="any" value={edit[t.type] ?? "0"} onChange={(e) => setEdit({ ...edit, [t.type]: e.target.value })} className={inputCls} /></label>)}
            </div>
            <button onClick={saveWeights} className={`mt-5 ${primaryBtn}`}>Enregistrer les pondérations</button>
            {weights && weights.subjects.length > 0 && (
              <div className="mt-6">
                <p className="text-sm font-semibold text-slate-900">Matières avec une pondération propre</p>
                <ul className="mt-2 space-y-2">
                  {weights.subjects.map((s) => (
                    <li key={s.subjectId} className="flex flex-wrap items-center justify-between gap-3 rounded-xl bg-slate-50 px-4 py-2 text-sm text-slate-700">
                      <span><span className="font-medium">{s.subjectName}</span> : {s.weights.map((w) => `${EVAL_TYPES.find((t) => t.type === w.evaluationType)?.label ?? w.evaluationType} ${w.weight}`).join(" · ")}</span>
                      <button onClick={() => clear(s.subjectId)} className={`${smallBtn} text-red-600`}>Revenir au défaut</button>
                    </li>
                  ))}
                </ul>
              </div>
            )}
          </section>
        </div>
      )}
    </AdminShell>
  );
}