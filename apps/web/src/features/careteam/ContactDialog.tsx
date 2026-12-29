import type { EmergencyContact, EmergencyContactCreate } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { Dialog } from '../../components/ui/Dialog';
import { CheckField, SelectField, TextField } from '../../components/ui/Field';
import { useForm } from '../../components/ui/useForm';
import { useToast } from '../../components/ui/useToast';
import { parsePhone, phoneText } from '../../lib/person';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { usePhoneProblem } from '../profile/usePhoneProblem';
import { CONTACTS } from './paths';
import { relationOptions } from './texts';

const pt = {
  add: 'Juntar contacto',
  change: 'Mudar contacto',
  name: 'Nome',
  noName: 'Escreva o nome desta pessoa.',
  phone: 'Telefone',
  relation: 'O que é seu? (opcional)',
  choose: 'Escolher',
  text: 'Avisar por mensagem (SMS) se eu não responder a um alerta',
  notice: 'Ao guardar, esta pessoa recebe uma mensagem a dizer que é seu contacto de emergência.',
  save: 'Guardar contacto',
  saved: (name: string) => `Contacto guardado: ${name}`,
  wrong: 'Este valor não foi aceite.',
};
const en: typeof pt = {
  add: 'Add contact',
  change: 'Change contact',
  name: 'Name',
  noName: 'Enter the name of this person.',
  phone: 'Phone number',
  relation: 'How do you know them? (optional)',
  choose: 'Choose',
  text: 'Send them a text (SMS) if I do not respond to an alert',
  notice: 'When you save, this person gets a text saying they are your emergency contact.',
  save: 'Save contact',
  saved: (name) => `Contact saved: ${name}`,
  wrong: 'This value was not accepted.',
};

type Values = { full_name: string; phone: string; relationship: string; notify_by_sms: boolean };

/** Adds a contact, or changes the one it gets. */
export function ContactDialog({ contact, onClose }: { contact?: EmergencyContact; onClose: () => void }) {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const toast = useToast();
  const phoneProblem = usePhoneProblem();
  const send = useSend<EmergencyContact>([CONTACTS]);
  const { ref, values, field, onSubmit, showServerErrors } = useForm<Values>(
    {
      full_name: contact?.full_name ?? '',
      phone: contact ? phoneText(contact.phone) : '',
      relationship: contact?.relationship ?? '',
      notify_by_sms: contact?.notify_by_sms ?? true,
    },
    (v) => ({ full_name: v.full_name.trim() ? undefined : t.noName, phone: phoneProblem(v.phone) }),
  );
  const parsed = parsePhone(values.phone);
  const phone = 'number' in parsed ? parsed.number : '';
  // The API writes to whoever starts to get the texts: a new contact, or a new number.
  const getsText = values.notify_by_sms && (!contact?.notify_by_sms || contact.phone !== phone);

  function save(v: Values) {
    const body: EmergencyContactCreate = { full_name: v.full_name.trim(), phone, relationship: v.relationship || null, notify_by_sms: v.notify_by_sms };
    send.mutate(
      { method: contact ? 'PATCH' : 'POST', path: contact ? `${CONTACTS}/${contact.id}` : CONTACTS, body },
      {
        onSuccess: (saved) => {
          toast(t.saved(saved.full_name));
          onClose();
        },
        onError: (error) => showServerErrors(error, t.wrong),
      },
    );
  }

  return (
    <Dialog title={contact ? t.change : t.add} onClose={onClose}>
      <form ref={ref} className="form" noValidate onSubmit={onSubmit(save)}>
        <TextField label={t.name} autoComplete="off" maxLength={150} {...field('full_name')} />
        <TextField label={t.phone} type="tel" autoComplete="off" {...field('phone')} />
        <SelectField label={t.relation} empty={t.choose} options={relationOptions(locale, contact?.relationship)} {...field('relationship')} />
        <CheckField label={t.text} hint={getsText ? t.notice : undefined} {...field('notify_by_sms')} />
        <FormError error={send.error} />
        <Button type="submit" large busy={send.isPending}>
          {t.save}
        </Button>
      </form>
    </Dialog>
  );
}
