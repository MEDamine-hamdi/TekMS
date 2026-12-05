"use client";

import { ReactNode } from "react";
import { NavItem, RoleShell } from "./RoleShell";

const nav: NavItem[] = [
  { href: "/student", label: "Tableau de bord", exact: true },
  { href: "/student/subjects", label: "Mes matières" },
  { href: "/student/courses", label: "Mes cours" },
  { href: "/student/timetable", label: "Emploi du temps" },
  { href: "/student/results", label: "Mes résultats" },
  { href: "/student/retakes", label: "Rattrapages" },
  { href: "/student/annual", label: "Résultats annuels" },
  { href: "/student/progression", label: "Passage en année supérieure" },
  { href: "/student/complaints", label: "Réclamations de notes" },
  { href: "/student/history", label: "Historique académique" },
  { href: "/student/transcripts", label: "Relevés de notes" },
  { href: "/student/attendance", label: "Absences" },
  { href: "/student/certificates", label: "Certificats médicaux" },
  { href: "/student/elimination", label: "Seuil d'absences" },
  { href: "/student/grades", label: "Notes" },
  { href: "/student/assistant", label: "Assistant Tek-MS AI" },
  { href: "/student/requests", label: "Demandes de documents" },
  { href: "/student/internship-documents", label: "Documents de stage" },
  { href: "/student/internship", label: "Mon stage" },
  { href: "/student/messages", label: "Messagerie" },
  { href: "/student/exams", label: "Mes examens" },
  { href: "/student/notifications", label: "Notifications" },
  { href: "/student/profile", label: "Mon profil" },
];

export function StudentShell({ children }: { children: ReactNode }) {
  return (
    <RoleShell
      allowedRole="ROLE_STUDENT"
      badge="Espace étudiant"
      badgeClass="bg-sky-100 text-sky-700"
      nav={nav}
    >
      {children}
    </RoleShell>
  );
}