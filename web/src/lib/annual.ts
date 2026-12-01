import { AnnualResult, SemesterResult } from "@/lib/results";

export type AnnualStatus = { classId: number; className: string; academicYear: string; status: string; calculatedAt: string | null; calculatedBy: string | null; submittedAt: string | null; approvedAt: string | null; approvedBy: string | null; publishedAt: string | null; publishedBy: string | null; note: string | null; students: number };
export type AnnualRow = { studentId: number; name: string; number: string; s1: number | null; s1Status: string | null; s2: number | null; s2Status: string | null; annual: number | null; status: string; creditsObtained: number; creditsTotal: number };
export type AnnualView = { status: AnnualStatus; rows: AnnualRow[] };
export type AnnualDetail = { name: string; number: string; classStatus: string; s1: SemesterResult | null; s2: SemesterResult | null; annual: AnnualResult };
export type StudentAnnual = { classId: number; className: string; academicYear: string; s1: SemesterResult | null; s2: SemesterResult | null; annual: AnnualResult | null };

export function explainAnnual(message: string, status: number): string {
  if (status === 403) return "Vous n'avez pas la permission de gérer les résultats.";
  if (message.includes("Both semesters")) return "Les deux semestres doivent d'abord être approuvés (délibération).";
  if (message.includes("retake session")) return "Une session de rattrapage n'est pas terminée : faites approuver ses résultats d'abord.";
  if (message.includes("annual results")) return "Les résultats annuels sont en délibération, approuvés ou publiés : rouvrez-les d'abord.";
  if (message.includes("needs the results")) return "Cette action n'est pas possible à l'étape actuelle.";
  if (message.includes("Only approved")) return "Seuls des résultats approuvés ou publiés peuvent être rouverts.";
  return message;
}