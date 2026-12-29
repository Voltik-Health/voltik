import { Link, Navigate, useLocation } from 'react-router';

import type { DiabetesType, License, Patient, PatientCreate, Therapy } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { CheckField, ChoiceField, SelectField, TextField } from '../../components/ui/Field';
import { PageHead } from '../../components/ui/PageHead';
import { useForm } from '../../components/ui/useForm';
import { useToast } from '../../components/ui/useToast';
import { dayOf } from '../../lib/dates';
import { firstName } from '../../lib/names';
import { FIRST_BIRTH_DATE } from '../../lib/person';
import type { Choice } from '../auth/choice';
import { useCopy } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { useErrorText } from '../portal/useErrorText';
import { LimitsFields } from '../profile/LimitsFields';
import { diabetesNames, therapyNames } from '../profile/texts';
import { useLimitsCheck } from '../profile/useLimitsCheck';
import { useMe, useSession } from '../session/sessionContext';

const pt = {
  hello: (name: string) => `Olá, ${name}`,
  about: 'Usamos isto para mostrar os valores e alertas certos para si. Pode mudar mais tarde.',
  back: 'Escolher outro perfil',
  diabetes: 'A sua diabetes',
  birth: 'Data de nascimento',
  badBirth: 'Escreva a sua data de nascimento, com o ano em quatro números.',
  type: 'Tipo de diabetes',
  noType: 'Escolha o tipo de diabetes.',
  therapy: 'Tratamento (opcional)',
  noTherapy: 'Escolher',
  limits: 'Os seus limites',
  company: 'Tem um código da empresa?',
  code: 'Código da empresa (opcional)',
  codeHint: 'Só se a sua empresa lhe deu um código do plano empresarial. Ex.: MVALE-7Q4K',
  codeFailed: (why: string) => `O perfil foi criado, mas o código não ficou ativo. ${why} Pode tentar outra vez em Perfil, «Subscrição».`,
  consent: 'Antes de começar',
  consentAbout: 'Para acompanhar a sua glicemia precisamos do seu acordo.',
  terms: 'Aceito os termos de utilização da Voltik.',
  readTerms: 'Ler os termos',
  health: 'Autorizo o tratamento dos meus dados de saúde (glicemia, refeições, insulina e atividade) para me enviar alertas e relatórios.',
  readHealth: 'Ler a política de privacidade',
  needed: 'É preciso para criar o perfil.',
  servers: 'Os dados ficam em servidores na Europa (Suíça). Pode retirar o consentimento e apagar a conta a qualquer momento no seu perfil.',
  create: 'Criar perfil',
  created: 'Perfil criado',
  wrong: 'Este valor não foi aceite.',
};
const en: typeof pt = {
  hello: (name) => `Hello, ${name}`,
  about: 'We use this to show the right values and alerts for you. You can change it later.',
  back: 'Choose another profile',
  diabetes: 'Your diabetes',
  birth: 'Date of birth',
  badBirth: 'Enter your date of birth, with the year in four digits.',
  type: 'Type of diabetes',
  noType: 'Choose the type of diabetes.',
  therapy: 'Treatment (optional)',
  noTherapy: 'Choose',
  limits: 'Your limits',
  company: 'Do you have a company code?',
  code: 'Company code (optional)',
  codeHint: 'Only if your employer gave you a business plan code. E.g. MVALE-7Q4K',
  codeFailed: (why) => `Your profile was created, but the code is not active. ${why} You can try again in Profile, “Subscription”.`,
  consent: 'Before you start',
  consentAbout: 'To follow your glucose we need your agreement.',
  terms: 'I accept the Voltik terms of use.',
  readTerms: 'Read the terms',
  health: 'I allow the processing of my health data (glucose, meals, insulin and activity) to send me alerts and reports.',
  readHealth: 'Read the privacy policy',
  needed: 'We need this to create the profile.',
  servers: 'The data is kept on servers in Europe (Switzerland). You can withdraw consent and delete the account at any time in your profile.',
  create: 'Create profile',
  created: 'Profile created',
  wrong: 'This value was not accepted.',
};

/** The version of the terms and of the privacy policy that is in force (features/legal). */
const VERSION = '1.0';

type Values = {
  birth_date: string;
  diabetes_type: string;
  current_therapy: string;
  target_min_mg_dl: string;
  target_max_mg_dl: string;
  code: string;
  terms: boolean;
  health: boolean;
};

const optionsOf = <T extends string>(names: Record<T, string>) => (Object.keys(names) as T[]).map((value) => ({ value, label: names[value] }));

/** /portal/comecar/paciente: what Voltik needs to know before it can follow the glucose of someone. */
export function PatientStartPage() {
  const t = useCopy({ pt, en });
  const types = useCopy(diabetesNames);
  const therapies = useCopy(therapyNames);
  const me = useMe();
  const { updateMe } = useSession();
  const choice = useLocation().state as Choice | null;
  const toast = useToast();
  const errorText = useErrorText();
  const checkLimits = useLimitsCheck();
  const profile = useSend<Patient>([]);
  const license = useSend<License>([]);
  const today = dayOf(new Date());

  const { ref, field, onSubmit, showServerErrors } = useForm<Values>(
    {
      birth_date: '',
      diabetes_type: '',
      current_therapy: '',
      target_min_mg_dl: '70',
      target_max_mg_dl: '180',
      code: choice?.role === 'paciente' ? (choice.code ?? '') : '',
      terms: false,
      health: false,
    },
    (v) => ({
      birth_date: v.birth_date >= FIRST_BIRTH_DATE && v.birth_date <= today ? undefined : t.badBirth,
      diabetes_type: v.diabetes_type ? undefined : t.noType,
      ...checkLimits(v),
      terms: v.terms ? undefined : t.needed,
      health: v.health ? undefined : t.needed,
    }),
  );

  async function create(v: Values) {
    // The very low and the very high limits stay out: the API uses 55 and 250.
    const body: Omit<PatientCreate, 'critical_low_mg_dl' | 'critical_high_mg_dl'> = {
      birth_date: v.birth_date,
      diabetes_type: v.diabetes_type as DiabetesType,
      current_therapy: (v.current_therapy as Therapy) || undefined,
      target_min_mg_dl: Number(v.target_min_mg_dl),
      target_max_mg_dl: Number(v.target_max_mg_dl),
      consents: [
        { consent_type: 'terms_of_service', document_version: VERSION },
        { consent_type: 'health_data_processing', document_version: VERSION },
      ],
    };
    try {
      await profile.mutateAsync({ method: 'POST', path: '/v1/me/patient', body });
    } catch (error) {
      showServerErrors(error, t.wrong);
      return;
    }
    let message = t.created;
    if (v.code.trim()) {
      // The profile exists by now, so a wrong code does not undo it.
      await license.mutateAsync({ method: 'POST', path: '/v1/me/license', body: { code: v.code.trim() } }).catch((error: unknown) => {
        message = t.codeFailed(errorText(error));
      });
    }
    toast(message);
    updateMe({ ...me, profile_types: [...me.profile_types, 'patient'] }); // and then the line below opens the portal
  }

  if (me.profile_types.includes('patient')) return <Navigate to="/portal/paciente" replace />;
  return (
    <div className="page page--narrow">
      <PageHead title={t.hello(firstName(me.full_name))} back={{ to: '/portal/comecar', label: t.back }} />
      <p className="lede">{t.about}</p>
      <form ref={ref} className="sheet form" noValidate onSubmit={onSubmit((v) => void create(v))}>
        <section className="form__part" aria-labelledby="diabetes">
          <h2 id="diabetes">{t.diabetes}</h2>
          <TextField label={t.birth} type="date" min={FIRST_BIRTH_DATE} max={today} autoComplete="bday" {...field('birth_date')} />
          <ChoiceField label={t.type} inline options={optionsOf(types)} {...field('diabetes_type')} />
          <SelectField label={t.therapy} empty={t.noTherapy} options={optionsOf(therapies)} {...field('current_therapy')} />
        </section>

        <section className="form__part" aria-labelledby="limits">
          <h2 id="limits">{t.limits}</h2>
          <LimitsFields low={field('target_min_mg_dl')} high={field('target_max_mg_dl')} />
        </section>

        <section className="form__part" aria-labelledby="company">
          <h2 id="company">{t.company}</h2>
          <TextField label={t.code} hint={t.codeHint} autoComplete="off" autoCapitalize="characters" spellCheck={false} maxLength={30} {...field('code')} />
        </section>

        <section className="form__part" aria-labelledby="consent">
          <h2 id="consent">{t.consent}</h2>
          <p className="lede">{t.consentAbout}</p>
          <CheckField label={t.terms} hint={<ReadLink to="/termos">{t.readTerms}</ReadLink>} {...field('terms')} />
          <CheckField label={t.health} hint={<ReadLink to="/privacidade">{t.readHealth}</ReadLink>} {...field('health')} />
          <p className="muted">{t.servers}</p>
          <FormError error={profile.error} />
          <Button type="submit" large busy={profile.isPending || license.isPending}>
            {t.create}
          </Button>
        </section>
      </form>
    </div>
  );
}

const newTab = { pt: 'abre noutro separador', en: 'opens in a new tab' };

/** Opens beside the form, so that what is written in it is not lost. */
function ReadLink({ to, children }: { to: string; children: string }) {
  return (
    <Link to={to} target="_blank">
      {children} <span className="sr-only">({useCopy(newTab)})</span>
    </Link>
  );
}
