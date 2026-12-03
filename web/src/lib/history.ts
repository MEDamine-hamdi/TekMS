export type SemesterEntry = { phase: string; average: number | null; status: string; credits: number; creditsTotal: number; retakeAverage: number | null; retakeStatus: string | null };
export type AnnualEntry = { phase: string; average: number | null; status: string; credits: number; creditsTotal: number };
export type HistoryYear = { classId: number; className: string; level: string | null; academicYear: string; s1: SemesterEntry | null; s2: SemesterEntry | null; annual: AnnualEntry | null };
export type HistoryView = { name: string; number: string; years: HistoryYear[] };
export type StudentHit = { id: number; name: string; number: string };