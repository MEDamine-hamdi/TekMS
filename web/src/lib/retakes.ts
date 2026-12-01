import { SemesterResult } from "@/lib/results";

export type RetakeRules = { gradePolicy: string; capGrade: number | null; eligibility: string; component: string; maxSubjects: number | null };
export type SessionView = {
  id: number; name: string; type: string; classId: number; className: string; academicYear: string; semester: string; startDate: string; endDate: string;
  status: string; note: string | null; entries: number; graded: number; validated: number; publishedAt: string | null; completedAt: string | null; resultsPublishedAt: string | null;
};
export type SlotView = { id: number; subjectId: number; subjectName: string; date: string; startTime: string; endTime: string; room: string | null; professorId: number | null; professorName: string | null; students: number; submitted: number; validated: number };
export type EntryView = {
  id: number; studentId: number; studentName: string; studentNumber: string; subjectId: number; subjectName: string; reason: string | null; originalGrade: number | null;
  originalAverage: number | null; participation: string; grade: number | null; gradeStatus: string; finalGrade: number | null; returnNote: string | null;
};
export type ProfOption = { id: number; name: string };
export type SessionDetail = { session: SessionView; slots: SlotView[]; entries: EntryView[]; subjects: { id: number; name: string; code: string }[]; professors: Record<string, ProfOption[]> };
export type HistoryRow = { id: number; student: string; subject: string; action: string; oldGrade: number | null; newGrade: number | null; actor: string | null; reason: string | null; at: string };
export type ResultRow = { studentId: number; name: string; number: string; before: number | null; beforeStatus: string | null; after: number | null; afterStatus: string };
export type ResultDetail = { name: string; number: string; before: SemesterResult; after: SemesterResult; entries: EntryView[] };
export type ProfSlot = { slotId: number; sessionId: number; sessionName: string; className: string; semester: string; subjectName: string; date: string; startTime: string; endTime: string; room: string | null; sessionStatus: string; canEnter: boolean; entries: EntryView[] };
export type EligibleGroup = { className: string; academicYear: string; semester: string; subjects: { subject: string; basket: string; average: number | null; reason: string }[] };
export type StudentSlot = { subject: string; date: string | null; startTime: string | null; endTime: string | null; room: string | null; participation: string | null; originalGrade: number | null; retakeGrade: number | null; finalGrade: number | null };
export type StudentSession = { sessionId: number; name: string; status: string; className: string; startDate: string; endDate: string; subjects: StudentSlot[]; updated: SemesterResult | null; previousAverage: number | null; updatedAverage: number | null };
export type StudentRetakes = { eligible: EligibleGroup[]; sessions: StudentSession[] };

export const SESSION_STATUS: Record<string, { label: string; cls: string }> = {
  DRAFT: { label: "Brouillon", cls: "bg-slate-200 text-slate-700" },
  SCHEDULED: { label: "Calendrier publié", cls: "bg-blue-100 text-blue-700" },
  COMPLETED: { label: "Clôturée", cls: "bg-violet-100 text-violet-700" },
  PENDING_DELIBERATION: { label: "En délibération", cls: "bg-amber-100 text-amber-800" },
  APPROVED: { label: "Approuvée", cls: "bg-violet-100 text-violet-700" },
  PUBLISHED: { label: "Résultats publiés", cls: "bg-emerald-100 text-emerald-700" },
};
export const GRADE_STATUS: Record<string, { label: string; cls: string }> = {
  EMPTY: { label: "Pas de note", cls: "bg-slate-200 text-slate-600" },
  DRAFT: { label: "Brouillon", cls: "bg-amber-100 text-amber-800" },
  SUBMITTED: { label: "Soumise", cls: "bg-blue-100 text-blue-700" },
  VALIDATED: { label: "Validée", cls: "bg-emerald-100 text-emerald-700" },
};
export const PARTICIPATION: Record<string, string> = { PENDING: "À venir", PRESENT: "Présent", ABSENT: "Absent" };
export const HISTORY_ACTION: Record<string, string> = { ENTERED: "Note saisie", ABSENT: "Absence", SUBMITTED: "Soumise", VALIDATED: "Validée", RETURNED: "Renvoyée", CORRECTED: "Corrigée", AUTO_ABSENT: "Absent (clôture)" };
export const POLICY_LABEL: Record<string, string> = { REPLACE: "La note de rattrapage remplace l'originale", KEEP_HIGHEST: "On garde la meilleure des deux notes" };
export const ELIGIBILITY_LABEL: Record<string, string> = {
  BELOW_THRESHOLD_IN_FAILED_BASKETS: "Matières sous le seuil dans un panier non validé",
  ALL_SUBJECTS_OF_FAILED_BASKETS: "Toutes les matières d'un panier non validé",
  BELOW_THRESHOLD_IF_SEMESTER_FAILED: "Matières sous le seuil si le semestre n'est pas validé",
};
export const COMPONENT_LABEL: Record<string, string> = { EXAM: "Examen", QUIZ: "Quiz", ASSIGNMENT: "Devoir", PROJECT: "Projet", PRACTICAL: "Travaux pratiques" };

export const shortDay = (iso: string) => new Date(iso + "T12:00:00").toLocaleDateString(undefined, { weekday: "short", day: "2-digit", month: "short", year: "numeric" });
export const hour = (t: string | null) => (t ? t.slice(0, 5) : "");

export function explainRetake(message: string, status: number): string {
  if (status === 403) return "Action non autorisée.";
  if (message.includes("must be approved first")) return "Les résultats de la session principale doivent d'abord être approuvés.";
  if (message.includes("same room")) return "Deux examens utilisent la même salle au même moment.";
  if (message.includes("room is already used")) return "Une salle est déjà utilisée par une autre session à ce moment.";
  if (message.includes("professor has two")) return "Un professeur a deux examens au même moment.";
  if (message.includes("student has two")) return "Un étudiant a deux examens de rattrapage au même moment.";
  if (message.includes("does not teach")) return "Ce professeur n'enseigne pas cette matière.";
  if (message.includes("outside the session")) return "Une date est en dehors de la période de la session.";
  if (message.includes("Every subject needs")) return "Chaque matière a besoin d'une date et d'une heure avant la publication.";
  if (message.includes("generate the list")) return "Aucun étudiant éligible : générez d'abord la liste.";
  if (message.includes("not taken place")) return "L'examen n'a pas encore eu lieu.";
  if (message.includes("not validated yet")) return "Des notes ne sont pas encore validées.";
  if (message.includes("neither a grade")) return "Des étudiants n'ont ni note ni absence.";
  if (message.includes("not submitted")) return "Le professeur n'a pas soumis toutes les notes.";
  if (message.includes("already submitted")) return "Cette note est déjà soumise : l'administration doit la renvoyer.";
  if (message.includes("not assigned")) return "Cet examen de rattrapage ne vous est pas attribué.";
  if (message.includes("between 0 and")) return "La note doit être comprise entre 0 et le barème.";
  if (message.includes("not possible while")) return "Cette action n'est pas possible à l'étape actuelle de la session.";
  return message;
}