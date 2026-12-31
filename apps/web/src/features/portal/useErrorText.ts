import { useCallback } from 'react';

import { ApiError, NetworkError } from '../../api/client';
import { useCopy } from '../i18n/useLocale';

const pt = {
  offline: 'Sem ligação à Voltik. Nada foi guardado. Verifique a internet e tente novamente.',
  failed: 'Não foi possível. Tente novamente daqui a pouco.',
  codes: {
    validation_failed: 'Há dados que não foram aceites. Verifique-os e tente outra vez.',
    invalid_request: 'Há dados que não foram aceites. Verifique-os e tente outra vez.',
    rate_limited: 'Demasiadas tentativas seguidas. Espere um pouco e tente outra vez.',
    not_found: 'Isto já não existe. Pode ter sido apagado noutro sítio.',
    no_readings: 'Não há leituras nestes dias, por isso não há nada para o relatório.',
    active_sensor_exists: 'Já tem um sensor ligado. Desligue-o ou troque-o primeiro.',
    invite_limit_reached: 'Já tem 10 convites por usar. Cancele um para criar outro.',
    contact_limit_reached: 'Já tem 10 contactos, que é o máximo.',
    contact_exists: 'Já tem um contacto com este número.',
    code_not_found: 'Este código não existe. Confirme-o com a sua empresa.',
    code_unavailable: 'Este código já não está disponível. Pode ter sido usado, ou o contrato da empresa terminou.',
    already_licensed: 'Já usou um código de empresa. Só é possível usar um.',
    document_outdated: 'Os termos foram atualizados. Recarregue a página para os ver.',
    patient_profile_exists: 'Esta conta já tem um perfil. Recarregue a página.',
    reading_immutable: 'Os valores do sensor não se podem mudar nem apagar.',
    professional_has_patients: 'Ainda acompanha pacientes. Termine primeiro o acompanhamento de cada um.',
  } as Record<string, string>,
};

const en: typeof pt = {
  offline: 'No connection to Voltik. Nothing was saved. Check your internet and try again.',
  failed: 'That did not work. Try again in a moment.',
  codes: {
    validation_failed: 'Some details were not accepted. Check them and try again.',
    invalid_request: 'Some details were not accepted. Check them and try again.',
    rate_limited: 'Too many attempts in a row. Wait a little and try again.',
    not_found: 'This no longer exists. It may have been deleted somewhere else.',
    no_readings: 'There are no readings on these days, so there is nothing to report.',
    active_sensor_exists: 'You already have a sensor connected. Disconnect or replace it first.',
    invite_limit_reached: 'You already have 10 unused invitations. Cancel one to create another.',
    contact_limit_reached: 'You already have 10 contacts, which is the maximum.',
    contact_exists: 'You already have a contact with this number.',
    code_not_found: 'This code does not exist. Check it with your company.',
    code_unavailable: 'This code is no longer available. It may have been used, or the company’s contract has ended.',
    already_licensed: 'You have already used a company code. Only one can be used.',
    document_outdated: 'The terms were updated. Reload the page to see them.',
    patient_profile_exists: 'This account already has a profile. Reload the page.',
    reading_immutable: 'Sensor readings cannot be changed or deleted.',
    professional_has_patients: 'You still have patients. End the follow-up of each one first.',
  },
};

/** An error in words that say what happened and what to do. The codes are those of the API. */
export function useErrorText() {
  const t = useCopy({ pt, en });
  return useCallback(
    (error: unknown): string => {
      if (error instanceof NetworkError) return t.offline;
      return (error instanceof ApiError && t.codes[error.code]) || t.failed;
    },
    [t],
  );
}
