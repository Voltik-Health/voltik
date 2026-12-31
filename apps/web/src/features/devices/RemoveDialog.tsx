import type { Device } from '../../api/types';
import { ConfirmDialog } from '../../components/ui/Dialog';
import { useToast } from '../../components/ui/useToast';
import { useCopy } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { DEVICES } from './paths';
import { deviceName, deviceTexts } from './texts';

const pt = {
  ask: (name: string) => `Desligar ${name}?`,
  about: 'Deixa de enviar dados para a Voltik. O que já foi enviado continua no seu histórico, e pode voltar a ligar quando quiser.',
  yes: 'Sim, desligar',
  done: (name: string) => `${name}: desligado`,
};
const en: typeof pt = {
  ask: (name) => `Disconnect ${name}?`,
  about: 'It stops sending data to Voltik. What was already sent stays in your history, and you can connect it again at any time.',
  yes: 'Yes, disconnect',
  done: (name) => `${name}: disconnected`,
};

/** Asks before a device stops sending data. */
export function RemoveDialog({ device, onClose }: { device: Device; onClose: () => void }) {
  const t = useCopy({ pt, en });
  const name = deviceName(device, useCopy(deviceTexts));
  const toast = useToast();
  const send = useSend(['/v1/me']); // the home and the diary also show what the devices send
  function remove() {
    send.mutate(
      { method: 'DELETE', path: `${DEVICES}/${device.id}` },
      {
        onSuccess: () => {
          toast(t.done(name));
          onClose();
        },
      },
    );
  }
  return (
    <ConfirmDialog title={t.ask(name)} yes={t.yes} onYes={remove} busy={send.isPending} onClose={onClose}>
      <p>{t.about}</p>
      <FormError error={send.error} />
    </ConfirmDialog>
  );
}
