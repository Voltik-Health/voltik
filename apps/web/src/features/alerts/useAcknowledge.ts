import type { Alert } from '../../api/types';
import { useToast } from '../../components/ui/useToast';
import { useCopy } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { useErrorText } from '../portal/useErrorText';

const copy = { pt: { seen: 'Alerta visto.' }, en: { seen: 'Alert seen.' } };

/** 'Já vi': confirms an alert, which stops the warnings to everyone else. The same for the person and for whoever follows them. */
export function useAcknowledge() {
  const t = useCopy(copy);
  const toast = useToast();
  const errorText = useErrorText();
  const send = useSend<Alert>(['/v1/me/alerts', '/v1/caregiving', '/v1/patients', '/v1/professional']);
  return {
    busy: send.isPending,
    acknowledge: (alert: Alert) =>
      send.mutate(
        { method: 'POST', path: `/v1/me/alerts/${alert.id}/acknowledge` },
        { onSuccess: () => toast(t.seen), onError: (error) => toast(errorText(error)) },
      ),
  };
}
