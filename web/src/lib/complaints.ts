export type ComplaintRules = { windowDays: number; maxOpen: number };
export type SubjectOpt = { id: number; name: string };
export type Target = { classId: number; className: string; academicYear: string; semester: string; publishedAt: string | null; open: boolean; closedReason: string | null; subjects: SubjectOpt[] };
export type ComplaintRow = {
  id: number; studentId: number; studentName: string; studentNumber: string; classId: number; className: string; academicYear: string; semester: string;
  subjectId: number | null; subjectName: string | null; message: string; status: string; snapshotAverage: number | null; createdAt: string;
  resolvedAt: string | null; resolvedBy: string | null; resolution: string | null;
};
export type EventRow = { id: number; action: string; actor: string | null; actorRole: string; message: string | null; at: string };
export type ComplaintDetail = { row: ComplaintRow; events: EventRow[] };

export const COMPLAINT_STATUS: Record<string, { label: string; cls: string }> = {
  OPEN: { label: "Déposée", cls: "bg-amber-100 text-amber-800" },
  IN_REVIEW: { label: "En cours d'examen", cls: "bg-blue-100 text-blue-700" },
  ACCEPTED: { label: "Acceptée", cls: "bg-emerald-100 text-emerald-700" },
  REJECTED: { label: "Refusée", cls: "bg-red-100 text-red-700" },
  WITHDRAWN: { label: "Retirée", cls: "bg-slate-200 text-slate-600" },
};
export const EVENT_LABEL: Record<string, string> = {
  SUBMITTED: "Réclamation déposée", TAKEN: "Prise en charge", COMMENT: "Message", ACCEPTED: "Acceptée", REJECTED: "Refusée", WITHDRAWN: "Retirée",
};

export const semesterLabel = (s: string) => (s === "S1" ? "Semestre 1" : "Semestre 2");
export const isActive = (status: string) => status === "OPEN" || status === "IN_REVIEW";

export function explainComplaint(message: string, status: number): string {
  if (status === 403) return "Action non autorisée.";
  if (message.includes("period for these results is over")) return "Le délai de réclamation pour ces résultats est dépassé.";
  if (message.includes("complaints in progress")) return "Vous avez déjà le nombre maximal de réclamations en cours : attendez qu'une soit traitée.";
  if (message.includes("already in progress")) return "Une réclamation sur ce résultat est déjà en cours.";
  if (message.includes("not part of your result")) return "Cette matière ne fait pas partie de votre résultat.";
  if (message.includes("not published")) return "Ces résultats ne sont pas publiés.";
  if (message.includes("cannot be changed this way")) return "Cette réclamation est déjà clôturée.";
  if (message.includes("not your")) return "Cette réclamation ne vous appartient pas.";
  if (status === 400) return "Vérifiez les champs : le message doit contenir au moins 10 caractères.";
  return message;
}