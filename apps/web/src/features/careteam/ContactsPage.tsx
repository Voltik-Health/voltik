import { useState } from 'react';

import type { EmergencyContact, EmergencyContactList } from '../../api/types';
import { PhoneIcon, PlusIcon } from '../../components/icons';
import { Button } from '../../components/ui/Button';
import { ConfirmDialog } from '../../components/ui/Dialog';
import { PageHead } from '../../components/ui/PageHead';
import { EmptyState, Loaded } from '../../components/ui/states';
import { useToast } from '../../components/ui/useToast';
import { phoneText } from '../../lib/person';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useGet, useSend } from '../portal/data';
import { useErrorText } from '../portal/useErrorText';
import { ContactDialog } from './ContactDialog';
import { CONTACTS } from './paths';
import { relationText } from './texts';
import './careteam.css';

const pt = {
  title: 'Contactos de emergência',
  back: 'Perfil',
  about: 'Se o valor ficar muito baixo ou muito alto e não responder ao alerta, a Voltik envia-lhes uma mensagem, uma pessoa de cada vez, por esta ordem.',
  call112: 'A Voltik não liga ao 112 por si.',
  add: 'Juntar contacto',
  none: 'Nenhum contacto',
  noneAbout: 'Junte alguém a quem possa ligar.',
  noText: 'Só para ligar, sem mensagens',
  call: 'Ligar a',
  first: 'Pôr primeiro',
  change: 'Mudar',
  remove: 'Tirar',
  removeAsk: (name: string) => `Tirar ${name} dos contactos?`,
  removeAbout: 'Esta pessoa deixa de ser avisada se não responder a um alerta.',
  removeYes: 'Sim, tirar',
  removed: (name: string) => `${name} já não está nos contactos`,
  moved: (name: string) => `${name} é agora a primeira pessoa a ser avisada`,
};
const en: typeof pt = {
  title: 'Emergency contacts',
  back: 'Profile',
  about: 'If your glucose is very low or very high and you do not respond to the alert, Voltik sends them a text, one person at a time, in this order.',
  call112: 'Voltik does not call 112 for you.',
  add: 'Add contact',
  none: 'No contacts',
  noneAbout: 'Add someone you can call.',
  noText: 'Calls only, no texts',
  call: 'Call',
  first: 'Move to the top',
  change: 'Change',
  remove: 'Remove',
  removeAsk: (name) => `Remove ${name} from your contacts?`,
  removeAbout: 'This person will no longer be told if you do not respond to an alert.',
  removeYes: 'Yes, remove',
  removed: (name) => `${name} is no longer in your contacts`,
  moved: (name) => `${name} is now the first person to be told`,
};

/** Who gets a text when an alert is not answered, in order. */
export function ContactsPage() {
  const t = useCopy({ pt, en });
  const contacts = useGet<EmergencyContactList>(CONTACTS);
  const [adding, setAdding] = useState(false);
  const add = (
    <Button icon={<PlusIcon />} onClick={() => setAdding(true)}>
      {t.add}
    </Button>
  );
  return (
    <div className="page page--narrow">
      <PageHead title={t.title} back={{ to: '/portal/paciente/perfil', label: t.back }} />
      <p className="lede">
        {t.about} <strong>{t.call112}</strong>
      </p>
      <Loaded
        query={contacts}
        isEmpty={({ items }) => items.length === 0}
        empty={
          <EmptyState icon={<PhoneIcon />} title={t.none} action={add}>
            {t.noneAbout}
          </EmptyState>
        }
      >
        {({ items }) => (
          <section className="block" aria-label={t.title}>
            <ol className="rows">
              {items.map((contact) => (
                <ContactRow key={contact.id} contact={contact} all={items} />
              ))}
            </ol>
            <div className="actions">{add}</div>
          </section>
        )}
      </Loaded>
      {adding && <ContactDialog onClose={() => setAdding(false)} />}
    </div>
  );
}

function ContactRow({ contact, all }: { contact: EmergencyContact; all: EmergencyContact[] }) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const toast = useToast();
  const errorText = useErrorText();
  const send = useSend<unknown>([CONTACTS]);
  const [open, setOpen] = useState<'change' | 'remove' | null>(null);
  const { id, full_name: name, relationship, phone, notify_by_sms, call_priority } = contact;

  function remove() {
    send.mutate(
      { method: 'DELETE', path: `${CONTACTS}/${id}` },
      { onSuccess: () => toast(t.removed(name)), onError: (error) => toast(errorText(error)), onSettled: () => setOpen(null) },
    );
  }

  function putFirst() {
    const contact_ids = [id, ...all.map((c) => c.id).filter((other) => other !== id)];
    send.mutate(
      { method: 'PUT', path: `${CONTACTS}/order`, body: { contact_ids } },
      { onSuccess: () => toast(t.moved(name)), onError: (error) => toast(errorText(error)) },
    );
  }

  return (
    <li className="row">
      <span className="badge emergency-order" aria-hidden>
        {call_priority}
      </span>
      <span className="row__text">
        <strong>{name}</strong>
        <span>{[relationship && relationText(relationship, locale), phoneText(phone)].filter(Boolean).join(', ')}</span>
        {!notify_by_sms && <span>{t.noText}</span>}
      </span>
      <span className="actions">
        <a className="round" href={`tel:${phone}`} aria-label={`${t.call} ${name}`}>
          <PhoneIcon />
        </a>
        {call_priority > 1 && (
          <Button look="quiet" busy={send.isPending} onClick={putFirst}>
            {t.first} <span className="sr-only">{name}</span>
          </Button>
        )}
        <Button look="quiet" onClick={() => setOpen('change')}>
          {t.change} <span className="sr-only">{name}</span>
        </Button>
        <Button look="quiet" onClick={() => setOpen('remove')}>
          {t.remove} <span className="sr-only">{name}</span>
        </Button>
      </span>
      {open === 'change' && <ContactDialog contact={contact} onClose={() => setOpen(null)} />}
      {open === 'remove' && (
        <ConfirmDialog title={t.removeAsk(name)} yes={t.removeYes} onYes={remove} busy={send.isPending} onClose={() => setOpen(null)}>
          <p>{t.removeAbout}</p>
        </ConfirmDialog>
      )}
    </li>
  );
}
