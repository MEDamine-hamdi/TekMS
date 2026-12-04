export type ProgressionRules = { conditionalEnabled: boolean; maxMissingCredits: number; minAnnualAverage: number };
export type ProgressionStatus = {
  classId: number; className: string; academicYear: string; status: string; calculatedAt: string | null; calculatedBy: string | null; submittedAt: string | null;
  approvedAt: string | null; approvedBy: string | null; publishedAt: string | null; publishedBy: string | null; note: string | null; students: number;
};
export type ProgressionRow = {
  studentId: number; name: string; number: string; annualAverage: number | null; annualStatus: string | null; credits: number; creditsTotal: number;
  missingCredits: number; proposed: string; overrideDecision: string | null; finalDecision: string; explanation: string | null; overrideReason: string | null; overriddenBy: string | null;
};
export type ProgressionView = { status: ProgressionStatus; rows: ProgressionRow[] };
export type StudentProgression = { classId: number; className: string; academicYear: string; decision: string; explanation: string | null; annualAverage: number | null; credits: number; creditsTotal: number; missingCredits: number; byJury: boolean };

export const DECISION: Record<string, { label: string; cls: string }> = {
  PROMOTED: { label: "Admis(e) en année supérieure", cls: "bg-emerald-100 text-emerald-700" },
  CONDITIONAL: { label: "Admis(e) conditionnellement", cls: "bg-blue-100 text-blue-700" },
  REPEAT: { label: "Redoublement", cls: "bg-red-100 text-red-700" },
  PENDING: { label: "En attente de délibération", cls: "bg-amber-100 text-amber-800" },
};

export function explainProgression(message: string, status: number): string {
  if (status === 403) return "Vous n'avez pas la permission de gérer les résultats académiques.";
  if (message.includes("annual results must be approved") || message.includes("no longer approved")) return "Les résultats annuels de la classe doivent d'abord être approuvés.";
  if (message.includes("under deliberation, approved or published")) return "Le passage est en délibération, approuvé ou publié : rouvrez-le d'abord.";
  if (message.includes("needs the progression")) return "Cette action n'est pas possible à l'étape actuelle.";
  if (message.includes("A reason is required")) return "Un motif est obligatoire pour modifier une décision.";
  if (message.includes("maximum of missing credits")) return "Le nombre maximal de crédits manquants doit être compris entre 0 et 300.";
  if (message.includes("minimum annual average")) return "La moyenne annuelle minimale doit être comprise entre 0 et 100.";
  if (message.includes("Only approved")) return "Seuls des résultats approuvés ou publiés peuvent être rouverts.";
  return message;
}