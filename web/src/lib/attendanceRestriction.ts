export type AttendanceRules = { mode: string };
export type ExclusionRow = { id: number; studentId: number; studentName: string; studentNumber: string; subjectId: number; subjectName: string; absences: number; maxAbsences: number; overridden: boolean; overrideReason: string | null; overriddenBy: string | null };
export type FlagRow = { studentId: number; studentName: string; studentNumber: string; subjectId: number; subjectName: string; absences: number; maxAbsences: number };
export type AttendanceView = { mode: string; exclusions: ExclusionRow[]; flagged: FlagRow[] };

export const MODE_LABEL: Record<string, { label: string; help: string }> = {
  NONE: { label: "Aucun effet", help: "Une élimination pour absences n'a aucune conséquence sur le rattrapage (réglage par défaut)." },
  FLAG: { label: "Signaler seulement", help: "Les étudiants éliminés pour absences restent convoqués au rattrapage, mais l'administration les voit signalés." },
  EXCLUDE: { label: "Exclure du rattrapage de la matière", help: "Un étudiant éliminé pour absences dans une matière n'est pas convoqué au rattrapage de cette matière, sauf si un agent l'autorise en indiquant un motif." },
};

export function explainAttendance(message: string, status: number): string {
  if (status === 403) return "Vous n'avez pas la permission de gérer les résultats académiques.";
  if (message.includes("must be approved first")) return "Les résultats de la session principale doivent d'abord être approuvés.";
  if (message.includes("not possible while")) return "Cette action n'est pas possible à l'étape actuelle de la session.";
  return message;
}