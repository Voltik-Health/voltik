import { useSession } from '../session/sessionContext';
import { ClinicianAgenda } from './ClinicianAgenda';
import { Messages } from './Messages';
import { PatientDoctor } from './PatientDoctor';

// The pages of the portal (features/portal/routes.tsx): each view with the `fetch` of whoever
// is signed in. It is the same function between renders, or the views would load again.

/** "Médico", for the patient. */
export function DoctorPage() {
  return <PatientDoctor request={useSession().request} />;
}

/** "Consultas", for the clinician. */
export function VisitsPage() {
  return <ClinicianAgenda request={useSession().request} />;
}

/** "Mensagens", for the clinician. */
export function MessagesPage() {
  return <Messages request={useSession().request} side="professional" />;
}
