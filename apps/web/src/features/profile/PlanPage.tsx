import type { License } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { Chip } from '../../components/ui/Chip';
import { TextField } from '../../components/ui/Field';
import { PageHead } from '../../components/ui/PageHead';
import { Loaded } from '../../components/ui/states';
import { useForm } from '../../components/ui/useForm';
import { useToast } from '../../components/ui/useToast';
import { dateText, dayOf } from '../../lib/dates';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useGet, useSend } from '../portal/data';
import { FormError } from '../portal/FormError';

const pt = {
  title: 'Subscrição',
  back: 'Perfil',
  active: 'Ativo',
  offered: (company: string) => `Oferecido por ${company}`,
  until: (day: string) => `Até ${day}`,
  off: (company: string) => `A licença de ${company} não está ativa agora.`,
  note: 'A sua empresa nunca vê os seus valores. Se sair da empresa, passa para o plano individual e mantém todo o histórico.',
  ask: 'Tem um código da empresa?',
  why: 'É a empresa que lho dá, se tiver o plano empresarial da Voltik.',
  code: 'Código da empresa',
  noCode: 'Escreva o código.',
  use: 'Usar código',
  used: 'Plano da empresa ativado',
};
const en: typeof pt = {
  title: 'Subscription',
  back: 'Profile',
  active: 'Active',
  offered: (company) => `Offered by ${company}`,
  until: (day) => `Until ${day}`,
  off: (company) => `The licence from ${company} is not active right now.`,
  note: 'Your company never sees your values. If you leave the company, you move to the individual plan and keep all your history.',
  ask: 'Do you have a company code?',
  why: 'Your company gives it to you, if it has a Voltik business plan.',
  code: 'Company code',
  noCode: 'Enter the code.',
  use: 'Use code',
  used: 'Company plan activated',
};

const LICENSE = '/v1/me/license';

/** /portal/paciente/perfil/subscricao: the plan in force, and the code that an employer gives. */
export function PlanPage() {
  const t = useCopy({ pt, en });
  const locale = useLocale();
  const license = useGet<License>(LICENSE);
  return (
    <div className="page page--narrow">
      <PageHead title={t.title} back={{ to: '/portal/paciente/perfil', label: t.back }} />
      <Loaded query={license}>
        {({ source, plan_label, company, subscription }) => {
          const ends = source === 'company' ? company?.contract_end_date : subscription?.end_at && dayOf(subscription.end_at);
          return (
            <>
              <section className="sheet" aria-labelledby="plan">
                <Chip tone="ok">{t.active}</Chip>
                <h2 id="plan">{plan_label}</h2>
                {source === 'company' && company && <p>{t.offered(company.company_name)}</p>}
                {ends && <p className="muted">{t.until(dateText(ends, locale))}</p>}
                {company && !company.active && <p>{t.off(company.company_name)}</p>}
              </section>
              {!company && <CompanyCode />}
              <p className="muted">{t.note}</p>
            </>
          );
        }}
      </Loaded>
    </div>
  );
}

function CompanyCode() {
  const t = useCopy({ pt, en });
  const toast = useToast();
  const send = useSend<License>([LICENSE]);
  const { ref, field, onSubmit } = useForm({ code: '' }, (v) => ({ code: v.code.trim() ? undefined : t.noCode }));
  return (
    <form
      ref={ref}
      className="block"
      noValidate
      aria-labelledby="company"
      onSubmit={onSubmit((v) => send.mutate({ method: 'POST', path: LICENSE, body: { code: v.code.trim() } }, { onSuccess: () => toast(t.used) }))}
    >
      <h2 id="company">{t.ask}</h2>
      <TextField label={t.code} hint={t.why} autoComplete="off" autoCapitalize="characters" spellCheck={false} maxLength={30} {...field('code')} />
      <FormError error={send.error} />
      <div className="actions">
        <Button type="submit" busy={send.isPending}>
          {t.use}
        </Button>
      </div>
    </form>
  );
}
