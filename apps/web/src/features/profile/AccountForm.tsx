import type { Me } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { TextField } from '../../components/ui/Field';
import { useForm } from '../../components/ui/useForm';
import { useToast } from '../../components/ui/useToast';
import { parsePhone, phoneText } from '../../lib/person';
import { useCopy } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { useMe, useSession } from '../session/sessionContext';
import { usePhoneProblem } from './usePhoneProblem';

const pt = {
  title: 'Nome e telefone',
  name: 'Nome',
  noName: 'Escreva o seu nome.',
  phone: 'Telefone (opcional)',
  email: 'O email é o da conta com que entra na Voltik, e muda-se nessa conta.',
  save: 'Guardar conta',
  saved: 'Conta guardada',
  wrong: 'Este valor não foi aceite.',
};
const en: typeof pt = {
  title: 'Name and phone',
  name: 'Name',
  noName: 'Enter your name.',
  phone: 'Phone number (optional)',
  email: 'The email is that of the account you sign in with, and is changed there.',
  save: 'Save account',
  saved: 'Account saved',
  wrong: 'This value was not accepted.',
};

/** Name and phone, which every profile has. */
export function AccountForm() {
  const t = useCopy({ pt, en });
  const me = useMe();
  const { updateMe } = useSession();
  const toast = useToast();
  const phoneProblem = usePhoneProblem();
  const send = useSend<Me>([]);
  const { ref, field, onSubmit, showServerErrors } = useForm({ full_name: me.full_name, phone: me.phone ? phoneText(me.phone) : '' }, (v) => ({
    full_name: v.full_name.trim() ? undefined : t.noName,
    phone: v.phone.trim() ? phoneProblem(v.phone) : undefined,
  }));

  function save(v: { full_name: string; phone: string }) {
    const phone = v.phone.trim() ? parsePhone(v.phone) : null;
    send.mutate(
      { method: 'PATCH', path: '/v1/me', body: { full_name: v.full_name.trim().replace(/\s+/g, ' '), phone: phone && 'number' in phone ? phone.number : null } },
      {
        onSuccess: (account) => {
          updateMe(account);
          toast(t.saved);
        },
        onError: (error) => showServerErrors(error, t.wrong),
      },
    );
  }

  return (
    <form ref={ref} className="block" noValidate aria-labelledby="account-form" onSubmit={onSubmit(save)}>
      <h2 id="account-form">{t.title}</h2>
      <div className="form__pair">
        <TextField label={t.name} autoComplete="name" maxLength={150} {...field('full_name')} />
        <TextField label={t.phone} type="tel" autoComplete="tel" {...field('phone')} />
      </div>
      <p className="muted">
        {me.email} · {t.email}
      </p>
      <FormError error={send.error} />
      <div className="actions">
        <Button type="submit" busy={send.isPending}>
          {t.save}
        </Button>
      </div>
    </form>
  );
}
