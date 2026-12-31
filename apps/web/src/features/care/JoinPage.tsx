import { useLocation, useNavigate } from 'react-router';

import type { AcceptedCareInvite } from '../../api/types';
import { ApiError } from '../../api/client';
import { Button } from '../../components/ui/Button';
import { TextField } from '../../components/ui/Field';
import { PageHead } from '../../components/ui/PageHead';
import { useForm } from '../../components/ui/useForm';
import { useToast } from '../../components/ui/useToast';
import type { Choice } from '../auth/choice';
import { useCopy } from '../i18n/useLocale';
import { areasOf } from '../portal/areas';
import { useSend } from '../portal/data';
import { useErrorText } from '../portal/useErrorText';
import { useMe, useSession } from '../session/sessionContext';

const pt = {
  title: 'Acompanhar alguém',
  titlePro: 'Juntar paciente com código',
  back: 'Voltar',
  code: 'Escreva o código que a pessoa lhe enviou',
  hint: 'São 8 letras e números. Ex.: K7MQ 2XRP',
  short: 'O código tem 8 letras e números.',
  join: 'Acompanhar',
  done: (name: string) => `Já está a acompanhar ${name}`,
  problems: {
    invite_not_found: 'Este código não funciona. Confirme-o ou peça outro: cada código só serve uma vez, durante 72 horas.',
    self_link: 'Este código é seu. Envie-o à pessoa que vai acompanhar os seus valores.',
    rate_limited: 'Tentou demasiados códigos. Espere uma hora e tente outra vez.',
  } as Record<string, string>,
  noCode: 'Não tem código?',
  ask: 'A pessoa abre a Voltik, vai a Perfil, «Quem vê os meus dados», e toca em «Convidar alguém».',
  askPro: 'O paciente abre a Voltik, vai a Perfil, «Quem vê os meus dados», toca em «Convidar alguém» e escolhe «Profissional de saúde».',
};
const en: typeof pt = {
  title: 'Follow someone',
  titlePro: 'Add a patient with a code',
  back: 'Back',
  code: 'Enter the code they sent you',
  hint: 'It has 8 letters and numbers. E.g. K7MQ 2XRP',
  short: 'The code has 8 letters and numbers.',
  join: 'Follow',
  done: (name) => `You are now following ${name}`,
  problems: {
    invite_not_found: 'This code does not work. Check it or ask for another: each code works only once, for 72 hours.',
    self_link: 'This code is yours. Send it to the person who will follow your readings.',
    rate_limited: 'Too many codes tried. Wait an hour and try again.',
  },
  noCode: 'No code?',
  ask: 'They open Voltik, go to Profile, “Who sees my data”, and tap “Invite someone”.',
  askPro: 'The patient opens Voltik, goes to Profile, “Who sees my data”, taps “Invite someone” and picks “Health professional”.',
};

/** Capital letters, without the spaces and dashes that people put in the middle. */
const clean = (code: string) => code.toUpperCase().replace(/[\s-]/g, '');

/** Starts to follow someone, with the code that they sent. The same page for a caregiver and for a clinician. */
export function JoinPage() {
  const t = useCopy({ pt, en });
  const me = useMe();
  const { updateMe } = useSession();
  const { pathname, state } = useLocation();
  const navigate = useNavigate();
  const toast = useToast();
  const errorText = useErrorText();
  const send = useSend<AcceptedCareInvite>(['/v1/caregiving', '/v1/professional']);
  const clinician = pathname.startsWith('/portal/clinico');
  const choice = state as Choice | null;
  const { ref, field, onSubmit } = useForm({ code: choice?.role === 'cuidador' ? (choice.code ?? '') : '' }, (v) => ({
    code: clean(v.code).length === 8 ? undefined : t.short,
  }));

  function join(code: string) {
    send.mutate(
      { method: 'POST', path: '/v1/care-invites/accept', body: { code } },
      {
        onSuccess: ({ invite_type, patient_id, patient_full_name }) => {
          toast(t.done(patient_full_name));
          if (invite_type === 'health_professional') return void navigate(`/portal/clinico/pacientes/${patient_id}`);
          // Whoever follows someone is a caregiver from now on.
          updateMe({ ...me, profile_types: [...new Set([...me.profile_types, 'caregiver' as const])] });
          void navigate(`/portal/cuidador/pessoas/${patient_id}`);
        },
      },
    );
  }

  const { error } = send;
  const problem = error && ((error instanceof ApiError && t.problems[error.code]) || errorText(error));
  const input = field('code');
  return (
    <div className="page page--narrow">
      <PageHead title={clinician ? t.titlePro : t.title} back={{ to: areasOf(me).length ? '..' : '/portal/comecar', label: t.back }} />
      <form ref={ref} className="sheet form" noValidate onSubmit={onSubmit((v) => join(clean(v.code)))}>
        <TextField
          label={t.code}
          hint={t.hint}
          className="join__code"
          autoComplete="off"
          autoCapitalize="characters"
          spellCheck={false}
          maxLength={12}
          {...input}
          error={input.error ?? (problem || undefined)}
        />
        <Button type="submit" large busy={send.isPending}>
          {t.join}
        </Button>
      </form>
      <section className="block" aria-labelledby="no-code">
        <h2 id="no-code">{t.noCode}</h2>
        <p className="lede">{clinician ? t.askPro : t.ask}</p>
      </section>
    </div>
  );
}
