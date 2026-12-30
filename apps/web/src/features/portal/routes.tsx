import type { ComponentType } from 'react';
import type { RouteObject } from 'react-router';

import { ErrorPage } from '../../pages/ErrorPage';
import type { AreaId } from './areas';

/** A page that is only downloaded when someone goes there. */
const page = <M,>(load: () => Promise<M>, pick: (module: M) => ComponentType) => async () => ({ Component: pick(await load()) });

/** The frame of one part of the portal, with its menu. */
const area = (id: AreaId) => async () => {
  const { AreaLayout } = await import('./AreaLayout');
  return { element: <AreaLayout area={id} /> };
};

// The first part of the address says who the page is for: `paciente`, `cuidador`
// or `clinico` (areas.tsx). Nothing of the portal is in the first download of the site.
export const portalRoute: RouteObject = {
  path: 'portal',
  lazy: page(() => import('./PortalRoot'), (m) => m.PortalRoot),
  errorElement: <ErrorPage />,
  // Shown while the files of a page opened directly are on their way.
  HydrateFallback: () => null,
  children: [
    { index: true, lazy: page(() => import('./PortalEntry'), (m) => m.PortalEntry) },
    {
      lazy: page(() => import('../start/StartFrame'), (m) => m.StartFrame),
      children: [
        { path: 'comecar', lazy: page(() => import('../start/StartPage'), (m) => m.StartPage) },
        { path: 'comecar/paciente', lazy: page(() => import('../start/PatientStartPage'), (m) => m.PatientStartPage) },
        { path: 'comecar/profissional', lazy: page(() => import('../start/ProfessionalStartPage'), (m) => m.ProfessionalStartPage) },
        { path: 'convite', lazy: page(() => import('../care/JoinPage'), (m) => m.JoinPage) },
      ],
    },
    {
      path: 'paciente',
      lazy: area('paciente'),
      children: [
        { index: true, lazy: page(() => import('../home/HomePage'), (m) => m.HomePage) },
        { path: 'diario', lazy: page(() => import('../diary/DiaryPage'), (m) => m.DiaryPage) },
        { path: 'diario/refeicao', lazy: page(() => import('../diary/MealPage'), (m) => m.MealPage) },
        { path: 'historico', lazy: page(() => import('../history/HistoryPage'), (m) => m.HistoryPage) },
        { path: 'historico/:reportId', lazy: page(() => import('../history/OwnReportPage'), (m) => m.OwnReportPage) },
        { path: 'alertas', lazy: page(() => import('../alerts/AlertsPage'), (m) => m.AlertsPage) },
        { path: 'medico', lazy: page(() => import('../telemedicine/pages'), (m) => m.DoctorPage) },
        { path: 'iris', lazy: page(() => import('../iris/IrisPage'), (m) => m.IrisPage) },
        { path: 'perfil', lazy: page(() => import('../profile/ProfilePage'), (m) => m.ProfilePage) },
        { path: 'perfil/dados', lazy: page(() => import('../profile/PersonalPage'), (m) => m.PersonalPage) },
        { path: 'perfil/limites', lazy: page(() => import('../profile/LimitsPage'), (m) => m.LimitsPage) },
        { path: 'perfil/equipa', lazy: page(() => import('../careteam/CareTeamPage'), (m) => m.CareTeamPage) },
        { path: 'perfil/emergencia', lazy: page(() => import('../careteam/ContactsPage'), (m) => m.ContactsPage) },
        { path: 'perfil/dispositivos', lazy: page(() => import('../devices/DevicesPage'), (m) => m.DevicesPage) },
        { path: 'perfil/subscricao', lazy: page(() => import('../profile/PlanPage'), (m) => m.PlanPage) },
      ],
    },
    {
      path: 'cuidador',
      lazy: area('cuidador'),
      children: [
        { index: true, lazy: page(() => import('../care/PeoplePage'), (m) => m.PeoplePage) },
        { path: 'pessoas/:patientId', lazy: page(() => import('../care/PersonPage'), (m) => m.PersonPage) },
        { path: 'pessoas/:patientId/relatorios/:reportId', lazy: page(() => import('../history/PatientReportPage'), (m) => m.PatientReportPage) },
        { path: 'alertas', lazy: page(() => import('../care/AllAlertsPage'), (m) => m.AllAlertsPage) },
        { path: 'convite', lazy: page(() => import('../care/JoinPage'), (m) => m.JoinPage) },
        { path: 'perfil', lazy: page(() => import('../care/CaregiverProfilePage'), (m) => m.CaregiverProfilePage) },
      ],
    },
    {
      path: 'clinico',
      lazy: area('clinico'),
      children: [
        { index: true, lazy: page(() => import('../clinic/PatientsPage'), (m) => m.PatientsPage) },
        { path: 'pacientes/:patientId', lazy: page(() => import('../clinic/PatientPage'), (m) => m.PatientPage) },
        { path: 'pacientes/:patientId/relatorios/:reportId', lazy: page(() => import('../history/PatientReportPage'), (m) => m.PatientReportPage) },
        { path: 'consultas', lazy: page(() => import('../telemedicine/pages'), (m) => m.VisitsPage) },
        { path: 'mensagens', lazy: page(() => import('../telemedicine/pages'), (m) => m.MessagesPage) },
        { path: 'convite', lazy: page(() => import('../care/JoinPage'), (m) => m.JoinPage) },
        { path: 'perfil', lazy: page(() => import('../clinic/ClinicianProfilePage'), (m) => m.ClinicianProfilePage) },
      ],
    },
  ],
};
