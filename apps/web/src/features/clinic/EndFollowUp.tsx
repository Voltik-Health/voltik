import { useState } from 'react';
import { useNavigate } from 'react-router';

import type { ClinicianPatient } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { ConfirmDialog } from '../../components/ui/Dialog';
import { useToast } from '../../components/ui/useToast';
import { useCopy } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { HOME, PATIENTS } from './paths';

const pt = {
  end: 'Terminar acompanhamento',
  ask: (name: string) => `Terminar o acompanhamento de ${name}?`,
  about: 'Deixa de ver os dados deste paciente e as consultas marcadas ficam canceladas. Para voltar, o paciente tem de fazer um novo convite.',
  yes: 'Sim, terminar',
  done: (name: string) => `Já não acompanha ${name}`,
};
const en: typeof pt = {
  end: 'End follow-up',
  ask: (name) => `End the follow-up of ${name}?`,
  about: 'You will stop seeing this patient’s data, and booked consultations are cancelled. To come back, the patient has to make a new invitation.',
  yes: 'Yes, end it',
  done: (name) => `You no longer follow ${name}`,
};

/** The clinician stops following a patient. */
export function EndFollowUp({ patient }: { patient: ClinicianPatient }) {
  const t = useCopy({ pt, en });
  const navigate = useNavigate();
  const toast = useToast();
  const send = useSend([PATIENTS]);
  const [asking, setAsking] = useState(false);

  function end() {
    send.mutate(
      { method: 'POST', path: `/v1/assignments/${patient.assignment_id}/end` },
      {
        onSuccess: () => {
          toast(t.done(patient.full_name));
          void navigate(HOME);
        },
      },
    );
  }

  return (
    <footer className="actions">
      <Button look="soft" onClick={() => setAsking(true)}>
        {t.end}
      </Button>
      {asking && (
        <ConfirmDialog title={t.ask(patient.full_name)} yes={t.yes} onYes={end} busy={send.isPending} onClose={() => setAsking(false)}>
          <p>{t.about}</p>
          <FormError error={send.error} />
        </ConfirmDialog>
      )}
    </footer>
  );
}
