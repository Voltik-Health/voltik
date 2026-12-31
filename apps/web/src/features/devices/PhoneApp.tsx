import type { Device, NightscoutSecret } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { CopyButton } from '../../components/ui/CopyButton';
import { useCopy } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { DEVICES } from './paths';
import './devices.css';

const pt = {
  install: 'Num telemóvel Android, instale o Juggluco ou o xDrip+ e ligue essa app ao sensor.',
  write: 'Nas definições de Nightscout da app, escreva o endereço e o segredo que a Voltik lhe dá.',
  turnOn: 'Ligue o envio. Cada valor chega à Voltik em cerca de um minuto.',
  create: 'Criar endereço e segredo',
  createAbout: 'Se já criou um segredo para este sensor, o anterior deixa de funcionar.',
  address: 'Endereço',
  secret: 'Segredo',
  once: 'Copie-o agora: o segredo não volta a aparecer. Quem o tiver pode enviar valores em seu nome.',
  copyAddress: 'Copiar endereço',
  copySecret: 'Copiar segredo',
  addressCopied: 'Endereço copiado',
  secretCopied: 'Segredo copiado',
};
const en: typeof pt = {
  install: 'On an Android phone, install Juggluco or xDrip+ and connect that app to the sensor.',
  write: 'In the Nightscout settings of the app, enter the address and the secret that Voltik gives you.',
  turnOn: 'Turn the upload on. Each reading reaches Voltik in about a minute.',
  create: 'Create address and secret',
  createAbout: 'If you already created a secret for this sensor, the old one stops working.',
  address: 'Address',
  secret: 'Secret',
  once: 'Copy it now: the secret is not shown again. Whoever has it can send readings in your name.',
  copyAddress: 'Copy address',
  copySecret: 'Copy secret',
  addressCopied: 'Address copied',
  secretCopied: 'Secret copied',
};

/**
 * How the readings of a real sensor get here: an app on the phone reads it and sends
 * them to the address, with the secret. Each secret takes the place of the one before,
 * so it is only made when it is asked for.
 */
export function PhoneApp({ sensor }: { sensor: Device }) {
  const t = useCopy({ pt, en });
  const send = useSend<NightscoutSecret>([]);
  return (
    <div className="phone-link">
      <ol>
        <li>{t.install}</li>
        <li>{t.write}</li>
        <li>{t.turnOn}</li>
      </ol>
      {!send.data && (
        <>
          <Button busy={send.isPending} onClick={() => send.mutate({ method: 'POST', path: `${DEVICES}/${sensor.id}/nightscout-secret` })}>
            {t.create}
          </Button>
          <p className="muted">{t.createAbout}</p>
        </>
      )}
      <div role="status">
        {send.data && (
          <>
            <dl>
              <dt>{t.address}</dt>
              <dd>{send.data.nightscout_url}</dd>
              <dt>{t.secret}</dt>
              <dd>{send.data.api_secret}</dd>
            </dl>
            <p>{t.once}</p>
            <div className="actions">
              <CopyButton text={send.data.nightscout_url} done={t.addressCopied} look="soft">
                {t.copyAddress}
              </CopyButton>
              <CopyButton text={send.data.api_secret} done={t.secretCopied} look="soft">
                {t.copySecret}
              </CopyButton>
            </div>
          </>
        )}
      </div>
      <FormError error={send.error} />
    </div>
  );
}
