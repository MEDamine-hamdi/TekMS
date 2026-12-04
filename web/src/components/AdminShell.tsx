"use client";

import { ReactNode } from "react";
import { NavItem, RoleShell } from "./RoleShell";

const nav: NavItem[] = [
  { href: "/admin/dashboard", label: "Tableau de bord", exact: true },
  { href: "/admin/professors", label: "Professeurs" },
  { href: "/admin/students", label: "Étudiants" },
  { href: "/admin/classes", label: "Classes" },
  { href: "/admin/subjects", label: "Matières" },
  { href: "/admin/enrollments", label: "Inscriptions" },
  { href: "/admin/timetables", label: "Emplois du temps" },
  { href: "/admin/grades", label: "Notes" },
  { href: "/admin/academic/results", label: "Résultats et délibération" },
  { href: "/admin/academic/retakes", label: "Rattrapage" },
  { href: "/admin/academic/annual", label: "Résultats annuels" },
  { href: "/admin/academic/progression", label: "Passage en année supérieure" },
  { href: "/admin/academic/attendance-rules", label: "Absences et rattrapage" },
  { href: "/admin/academic/complaints", label: "Réclamations de notes" },
  { href: "/admin/academic/history", label: "Historique des étudiants" },
  { href: "/admin/academic/reports", label: "Rapports et relevés" },
  { href: "/admin/academic/baskets", label: "Paniers de matières" },
  { href: "/admin/academic/rules", label: "Règles académiques" },
  { href: "/admin/agents", label: "Administrateurs" },
  { href: "/admin/announcements", label: "Annonces" },
  { href: "/admin/tasks", label: "Tâches" },
  { href: "/admin/exams", label: "Examens et surveillance" },
  { href: "/admin/exam-requests", label: "Demandes de surveillance" },
  { href: "/admin/elimination", label: "Éliminations" },
  { href: "/admin/messages", label: "Messagerie" },
  { href: "/admin/knowledge", label: "Base de connaissances" },
  { href: "/admin/requests", label: "Demandes de documents" },
  { href: "/admin/internship-documents", label: "Documents de stage" },
  { href: "/admin/certificates", label: "Certificats médicaux" },
  { href: "/admin/internships", label: "Stages et soutenances" },
  { href: "/admin/absences", label: "Absences des enseignants" },
  
  { href: "/admin/notifications", label: "Notifications" },
  { href: "/admin/profile", label: "Mon profil" },
];

export function AdminShell({ children }: { children: ReactNode }) {
  return (
    <RoleShell
      allowedRole="ROLE_ADMIN_AGENT"
      badge="Administration universitaire"
      badgeClass="bg-blue-100 text-blue-700"
      nav={nav}
    >
      {children}
    </RoleShell>
  );
}