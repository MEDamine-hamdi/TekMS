export type Rules = {
  gradingScale: number; basketThreshold: number; subjectThreshold: number; semesterThreshold: number; annualThreshold: number;
  semesterMethod: string; annualMethod: string; annualWeightS1: number; annualWeightS2: number; compensationBetweenBaskets: boolean;
  basketFloor: number | null; compensationBetweenSemesters: boolean; creditRule: string; missingGradePolicy: string;
  allowSubjectInSeveralBaskets: boolean; decimals: number;
};
export type WeightItem = { evaluationType: string; weight: number };
export type SubjectWeights = { subjectId: number; subjectName: string; subjectCode: string; weights: WeightItem[] };
export type WeightsView = { defaults: WeightItem[]; subjects: SubjectWeights[] };
export type SubjectOption = { id: number; name: string; code: string };
export type ClassOption = { id: number; name: string; level: string | null; academicYear: string; subjects: SubjectOption[] };
export type BasketSubjectView = { subjectId: number; name: string; code: string; coefficient: number; credits: number };
export type BasketView = {
  id: number; name: string; description: string | null; classId: number; className: string; level: string | null; academicYear: string; semester: string;
  thresholdOverride: number | null; threshold: number; totalCoefficient: number; totalCredits: number; subjects: BasketSubjectView[];
};

export const EVAL_TYPES: { type: string; label: string }[] = [
  { type: "EXAM", label: "Examen" },
  { type: "QUIZ", label: "Quiz" },
  { type: "ASSIGNMENT", label: "Devoir" },
  { type: "PROJECT", label: "Projet" },
  { type: "PRACTICAL", label: "Travaux pratiques" },
];

export function explain(message: string, status: number): string {
  if (status === 403) return "Vous n'avez pas la permission de gérer la configuration académique.";
  if (message.includes("already in the basket")) return `Cette matière est déjà dans un autre panier : ${message.split("basket")[1] ?? ""}`;
  if (message.includes("already exists")) return "Un panier de ce nom existe déjà dans cette classe et ce semestre.";
  if (message.includes("does not belong")) return "Une matière n'appartient pas à cette classe.";
  if (message.includes("appears twice")) return "Une matière apparaît deux fois.";
  if (message.includes("threshold")) return "Le seuil doit être compris entre 0 et le barème.";
  if (message.includes("grading scale")) return "Le barème doit être compris entre 1 et 100.";
  if (message.includes("weight")) return "Chaque pondération doit être comprise entre 0 et 100, avec au moins une pondération supérieure à 0.";
  if (message.includes("semester weights")) return "Pondérations de semestres invalides.";
  if (message.includes("Decimals")) return "Le nombre de décimales doit être compris entre 0 et 4.";
  if (message.includes("class of a basket")) return "La classe d'un panier ne peut pas changer.";
  if (message.includes("published") || message.includes("approved")) return "Les résultats de cette classe et de ce semestre sont validés : rouvrez-les avant de modifier.";
  return message;
}