"use client";

import { FormEvent, useCallback, useEffect, useState } from "react";
import { AdminShell } from "@/components/AdminShell";
import { ErrorBox, PageHeader, inputCls, primaryBtn, smallBtn } from "@/components/ui";
import { ApiError, apiFetch } from "@/lib/api";
import { BasketView, ClassOption, explain } from "@/lib/academic";

type Pick = { coefficient: string; credits: string };
const empty = { id: null as number | null, name: "", description: "", semester: "S1", threshold: "" };

export default function BasketsPage() {
  const [classes, setClasses] = useState<ClassOption[]>([]);
  const [classId, setClassId] = useState("");
  const [baskets, setBaskets] = useState<BasketView[]>([]);
  const [form, setForm] = useState(empty);
  const [picked, setPicked] = useState<Record<number, Pick>>({});
  const [show, setShow] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const cls = classes.find((c) => String(c.id) === classId);

  const loadClasses = useCallback(async () => {
    try {
      setClasses(await apiFetch<ClassOption[]>("/api/admin/academic/classes"));
    } catch (e) {
      if (e instanceof ApiError && e.status !== 401) setError(explain(e.message, e.status));
    }
  }, []);
  useEffect(() => {
    loadClasses();
  }, [loadClasses]);

  const loadBaskets = useCallback(async () => {
    if (!classId) {
      setBaskets([]);
      return;
    }
    try {
      setBaskets(await apiFetch<BasketView[]>(`/api/admin/academic/baskets?classId=${classId}`));
      setError(null);
    } catch (e) {
      if (e instanceof ApiError && e.status !== 401) setError(explain(e.message, e.status));
    }
  }, [classId]);
  useEffect(() => {
    loadBaskets();
    setShow(false);
  }, [loadBaskets]);

  function startEdit(b: BasketView) {
    setForm({ id: b.id, name: b.name, description: b.description ?? "", semester: b.semester, threshold: b.thresholdOverride === null ? "" : String(b.thresholdOverride) });
    setPicked(Object.fromEntries(b.subjects.map((s) => [s.subjectId, { coefficient: String(s.coefficient), credits: String(s.credits) }])));
    setShow(true);
  }

  function toggle(id: number) {
    setPicked((p) => {
      const next = { ...p };
      if (next[id]) delete next[id];
      else next[id] = { coefficient: "1", credits: "0" };
      return next;
    });
  }

  async function save(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError(null);
    try {
      const subjects = Object.entries(picked).map(([id, p]) => ({ subjectId: Number(id), coefficient: Number(p.coefficient), credits: Number(p.credits) }));
      await apiFetch(form.id ? `/api/admin/academic/baskets/${form.id}` : "/api/admin/academic/baskets", {
        method: form.id ? "PUT" : "POST",
        body: JSON.stringify({ name: form.name.trim(), description: form.description.trim() || null, classId: Number(classId), semester: form.semester, thresholdOverride: form.threshold.trim() === "" ? null : Number(form.threshold), subjects }),
      });
      setForm(empty);
      setPicked({});
      setShow(false);
      await loadBaskets();
    } catch (err) {
      if (err instanceof ApiError) setError(err.status === 400 ? `Panier refusé : ${explain(err.message, err.status)}` : explain(err.message, err.status));
    }
  }

  async function remove(b: BasketView) {
    if (!window.confirm(`Supprimer le panier « ${b.name} » ?`)) return;
    try {
      await apiFetch<void>(`/api/admin/academic/baskets/${b.id}`, { method: "DELETE" });
      await loadBaskets();
    } catch (err) {
      if (err instanceof ApiError) setError(explain(err.message, err.status));
    }
  }

  const used = new Set(baskets.filter((b) => b.id !== form.id).flatMap((b) => b.subjects.map((s) => s.subjectId)));
  const withoutBasket = cls ? cls.subjects.filter((s) => !baskets.some((b) => b.subjects.some((x) => x.subjectId === s.id))) : [];

  return (
    <AdminShell>
      <PageHeader title="Paniers de matières" subtitle="Groupez les matières d'une classe par semestre, avec leurs coefficients, leurs crédits et un seuil de validation." action={classId ? <button onClick={() => { setForm(empty); setPicked({}); setShow((v) => !v); }} className={primaryBtn}>{show ? "Fermer" : "+ Nouveau panier"}</button> : undefined} />
      <ErrorBox message={error} />
      <label className="mt-6 block max-w-xl text-sm font-medium text-slate-700">Classe
        <select value={classId} onChange={(e) => setClassId(e.target.value)} className={inputCls}><option value="">Choisir une classe...</option>{classes.map((c) => <option key={c.id} value={c.id}>{c.name} · {c.academicYear}{c.level ? ` · ${c.level}` : ""}</option>)}</select>
      </label>

      {show && cls && (
        <form onSubmit={save} className="mt-6 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="grid gap-4 sm:grid-cols-3">
            <label className="block text-sm font-medium text-slate-700 sm:col-span-2">Nom du panier<input required maxLength={150} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} className={inputCls} /></label>
            <label className="block text-sm font-medium text-slate-700">Semestre<select value={form.semester} onChange={(e) => setForm({ ...form, semester: e.target.value })} className={inputCls}><option value="S1">Semestre 1</option><option value="S2">Semestre 2</option></select></label>
            <label className="block text-sm font-medium text-slate-700 sm:col-span-2">Description<input maxLength={500} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} className={inputCls} /></label>
            <label className="block text-sm font-medium text-slate-700">Seuil de validation (vide = seuil de l&apos;établissement)<input type="number" min={0} step="any" value={form.threshold} onChange={(e) => setForm({ ...form, threshold: e.target.value })} className={inputCls} /></label>
          </div>
          <p className="mt-5 text-sm font-semibold text-slate-900">Matières du panier</p>
          <div className="mt-2 space-y-2">
            {cls.subjects.length === 0 && <p className="text-sm text-slate-500">Cette classe n&apos;a pas encore de matière.</p>}
            {cls.subjects.map((s) => {
              const p = picked[s.id];
              const taken = used.has(s.id);
              return (
                <div key={s.id} className={`flex flex-wrap items-center gap-3 rounded-xl border px-3 py-2 text-sm ${taken ? "border-slate-100 bg-slate-50 text-slate-400" : "border-slate-200 text-slate-800"}`}>
                  <label className="flex min-w-0 flex-1 items-center gap-3"><input type="checkbox" disabled={taken && !p} className="h-4 w-4 accent-blue-600" checked={!!p} onChange={() => toggle(s.id)} /><span className="truncate">{s.name} <span className="text-slate-400">({s.code})</span>{taken && !p ? " : déjà dans un autre panier" : ""}</span></label>
                  {p && (
                    <>
                      <label className="flex items-center gap-2 text-xs text-slate-600">Coefficient<input type="number" min={0.01} step="any" required value={p.coefficient} onChange={(e) => setPicked({ ...picked, [s.id]: { ...p, coefficient: e.target.value } })} className="w-20 rounded-lg border border-slate-200 px-2 py-1 text-sm" /></label>
                      <label className="flex items-center gap-2 text-xs text-slate-600">Crédits<input type="number" min={0} max={60} required value={p.credits} onChange={(e) => setPicked({ ...picked, [s.id]: { ...p, credits: e.target.value } })} className="w-20 rounded-lg border border-slate-200 px-2 py-1 text-sm" /></label>
                    </>
                  )}
                </div>
              );
            })}
          </div>
          <button type="submit" disabled={Object.keys(picked).length === 0} className={`mt-5 ${primaryBtn}`}>Enregistrer le panier</button>
        </form>
      )}

      {cls && (
        <div className="mt-6 space-y-6">
          {["S1", "S2"].map((sem) => (
            <section key={sem}>
              <h2 className="text-lg font-semibold">Semestre {sem === "S1" ? "1" : "2"}</h2>
              <div className="mt-3 grid gap-4 lg:grid-cols-2">
                {baskets.filter((b) => b.semester === sem).length === 0 && <p className="rounded-2xl border border-slate-200 bg-white p-5 text-sm text-slate-500">Aucun panier.</p>}
                {baskets.filter((b) => b.semester === sem).map((b) => (
                  <article key={b.id} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
                    <div className="flex items-start justify-between gap-3">
                      <div>
                        <h3 className="font-semibold text-slate-900">{b.name}</h3>
                        {b.description && <p className="text-sm text-slate-500">{b.description}</p>}
                        <p className="mt-1 text-xs text-slate-500">Seuil de validation : {b.threshold}{b.thresholdOverride === null ? " (établissement)" : ""} · {b.totalCredits} crédits · coefficients : {b.totalCoefficient}</p>
                      </div>
                      <div className="flex gap-2"><button onClick={() => startEdit(b)} className={smallBtn}>Modifier</button><button onClick={() => remove(b)} className={`${smallBtn} text-red-600`}>Supprimer</button></div>
                    </div>
                    <ul className="mt-3 divide-y divide-slate-100 text-sm">
                      {b.subjects.map((s) => <li key={s.subjectId} className="flex justify-between py-1.5"><span className="text-slate-800">{s.name} <span className="text-slate-400">({s.code})</span></span><span className="text-slate-500">coef. {s.coefficient} · {s.credits} cr.</span></li>)}
                    </ul>
                  </article>
                ))}
              </div>
            </section>
          ))}
          {withoutBasket.length > 0 && <p className="rounded-xl bg-amber-50 px-4 py-3 text-sm text-amber-800">Matières de la classe sans panier : {withoutBasket.map((s) => s.name).join(", ")}. Elles ne sont pas prises en compte dans les moyennes.</p>}
        </div>
      )}
    </AdminShell>
  );
}