export type Avail = { id: number; name: string; email: string; free: boolean; reason: string | null };
export type TaskStatus = "ASSIGNED" | "IN_PROGRESS" | "DONE" | "CANCELLED";
export type TaskRow = {
  id: number; title: string; description: string | null; date: string; startTime: string | null; endTime: string | null;
  professorId: number; professorName: string; status: TaskStatus; createdBy: string | null; createdAt: string;
  doneAt: string | null; professorNote: string | null; cancelReason: string | null;
};
export const TASK_STATUS: Record<TaskStatus, { label: string; cls: string }> = {
  ASSIGNED: { label: "À faire", cls: "bg-amber-100 text-amber-800" },
  IN_PROGRESS: { label: "En cours", cls: "bg-blue-100 text-blue-700" },
  DONE: { label: "Terminée", cls: "bg-emerald-100 text-emerald-700" },
  CANCELLED: { label: "Annulée", cls: "bg-slate-200 text-slate-600" },
};
export const dayLabel = (iso: string) => new Date(iso + "T12:00:00").toLocaleDateString(undefined, { weekday: "long", day: "2-digit", month: "long", year: "numeric" });
export const hour = (t: string | null) => (t ? t.slice(0, 5) : "");
export const slotText = (t: { startTime: string | null; endTime: string | null }) => (t.startTime ? `${hour(t.startTime)} - ${hour(t.endTime)}` : "Toute la journée");
export function explain(message: string, status: number): string {
  if (status === 403) return "Vous n'avez pas la permission de gérer les tâches.";
  if (message.includes("is not free")) return `Professeur non disponible : ${message.split("is not free:")[1]?.trim() ?? ""}`;
  if (message.includes("Only permanent")) return "Seuls les professeurs permanents peuvent recevoir des tâches.";
  if (message.includes("in the past")) return "La date est passée.";
  if (message.includes("both the start")) return "Renseignez l'heure de début et de fin, ou aucune des deux.";
  if (message.includes("end time")) return "L'heure de fin doit être après l'heure de début.";
  return message;
}