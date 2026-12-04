export type Component = { type: string; weight: number; average: number | null; count: number; missing: boolean };
export type SubjectResult = { subjectId: number; name: string; code: string; coefficient: number; credits: number; components: Component[]; average: number | null; provisional: number | null; status: string; passed: boolean; formula: string };
export type BasketResult = { id: number; name: string; threshold: number; subjects: SubjectResult[]; average: number | null; provisional: number | null; status: string; coefficientSum: number; credits: number; creditsObtained: number; retakeSubjectIds: number[]; formula: string };
export type SemesterResult = { average: number | null; provisional: number | null; status: string; reason: string; baskets: BasketResult[]; creditsTotal: number; creditsObtained: number; formula: string };
export type AnnualResult = { average: number | null; provisional: number | null; status: string; reason: string; creditsTotal: number; creditsObtained: number; formula: string };

export type StatusView = { classId: number; className: string; academicYear: string; semester: string; status: string; calculatedAt: string | null; calculatedBy: string | null; submittedAt: string | null; approvedAt: string | null; approvedBy: string | null; publishedAt: string | null; publishedBy: string | null; note: string | null; students: number };
export type BasketCell = { id: number; name: string; average: number | null; status: string };
export type StudentRow = { studentId: number; name: string; number: string; average: number | null; status: string; creditsObtained: number; creditsTotal: number; baskets: BasketCell[] };
export type ResultsView = { status: StatusView; rows: StudentRow[] };
export type Detail = { name: string; number: string; classStatus: string; result: SemesterResult };
export type AnnualRow = { studentId: number; name: string; number: string; s1: number | null; s1Status: string | null; s2: number | null; s2Status: string | null; annual: number | null; status: string; creditsObtained: number; creditsTotal: number; formula: string };
export type AuditRow = { id: number; action: string; actor: string | null; details: string | null; at: string };
export type StudentYear = { classId: number; className: string; academicYear: string; s1: SemesterResult | null; s2: SemesterResult | null; annual: AnnualResult | null };

export const PHASE: Record<string, { label: string; cls: string }> = {
  DRAFT: { label: "Brouillon", cls: "bg-slate-200 text-slate-700" },
  CALCULATED: { label: "Calculé", cls: "bg-blue-100 text-blue-700" },
  PENDING_DELIBERATION: { label: "En délibération", cls: "bg-amber-100 text-amber-800" },
  APPROVED: { label: "Approuvé", cls: "bg-violet-100 text-violet-700" },
  PUBLISHED: { label: "Publié", cls: "bg-emerald-100 text-emerald-700" },
};
export const VERDICT: Record<string, { label: string; cls: string }> = {
  VALIDATED: { label: "Validé", cls: "bg-emerald-100 text-emerald-700" },
  NOT_VALIDATED: { label: "Non validé", cls: "bg-red-100 text-red-700" },
  PENDING: { label: "En attente", cls: "bg-amber-100 text-amber-800" },
  COMPLETE: { label: "Complète", cls: "bg-emerald-100 text-emerald-700" },
};
export const TYPE_LABEL: Record<string, string> = { EXAM: "Examen", QUIZ: "Quiz", ASSIGNMENT: "Devoir", PROJECT: "Projet", PRACTICAL: "TP", RETAKE: "Rattrapage" };
export const ACTION_LABEL: Record<string, string> = { CALCULATED: "Calcul", SUBMITTED: "Soumis à la délibération", APPROVED: "Approuvé", REJECTED: "Refusé", PUBLISHED: "Publié", REOPENED: "Rouvert", PROGRESSION_CALCULATED: "Décisions de passage calculées", PROGRESSION_SUBMITTED: "Décisions soumises à la délibération", PROGRESSION_APPROVED: "Décisions approuvées", PROGRESSION_REJECTED: "Décisions refusées", PROGRESSION_PUBLISHED: "Décisions publiées", PROGRESSION_REOPENED: "Décisions rouvertes", PROGRESSION_OVERRIDE: "Décision modifiée par le jury", PROGRESSION_OVERRIDE_CLEARED: "Décision du jury annulée", RETAKE_ATTENDANCE_OVERRIDE: "Rattrapage autorisé malgré les absences", COMPLAINT_SUBMITTED: "Réclamation déposée", COMPLAINT_ACCEPTED: "Réclamation acceptée", COMPLAINT_REJECTED: "Réclamation refusée", RETAKE_SUBMITTED: "Rattrapage soumis à la délibération", RETAKE_APPROVED: "Rattrapage approuvé", RETAKE_REJECTED: "Rattrapage refusé", RETAKE_CLOSED: "Rattrapage clôturé", RETAKE_RESULTS_PUBLISHED: "Rattrapage publié", RETAKE_REOPENED: "Rattrapage rouvert", RETAKE_LIST_GENERATED: "Liste de rattrapage générée", RETAKE_SCHEDULE_PUBLISHED: "Calendrier de rattrapage publié", RETAKE_GRADE_CORRECTED: "Note de rattrapage corrigée", SESSION_CREATED: "Session créée" };

export const num = (v: number | null | undefined, d = 2) => (v === null || v === undefined ? "-" : v.toFixed(d));
export const stamp = (iso: string) => new Date(iso).toLocaleString(undefined, { day: "2-digit", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit" });

export function explainResults(message: string, status: number): string {
  if (status === 403) return "Vous n'avez pas la permission de gérer les résultats.";
  if (message.includes("No basket")) return "Aucun panier n'est défini pour cette classe et ce semestre.";
  if (message.includes("No student")) return "Aucun étudiant inscrit dans cette classe, ou semestre sans panier.";
  if (message.includes("reopen")) return "Les résultats sont en délibération, approuvés ou publiés : rouvrez-les d'abord.";
  if (message.includes("needs the results")) return "Cette action n'est pas possible à l'étape actuelle.";
  if (message.includes("Only approved")) return "Seuls des résultats approuvés ou publiés peuvent être rouverts.";
  return message;
}