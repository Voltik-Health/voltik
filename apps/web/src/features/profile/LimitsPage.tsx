import { useNavigate } from 'react-router';

import type { Patient } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { PageHead } from '../../components/ui/PageHead';
import { Loaded } from '../../components/ui/states';
import { useForm } from '../../components/ui/useForm';
import { useToast } from '../../components/ui/useToast';
import { useCopy } from '../i18n/useLocale';
import { useGet, useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { LimitsFields } from './LimitsFields';
import { useLimitsCheck } from './useLimitsCheck';

const pt = {
  title: 'Limites',
  back: 'Perfil',
  save: 'Guardar limites',
  saved: (low: string, high: string) => `Limites guardados: ${low} a ${high}`,
  wrong: 'Este limite não foi aceite.',
};
const en: typeof pt = {
  title: 'Limits',
  back: 'Profile',
  save: 'Save limits',
  saved: (low, high) => `Limits saved: ${low} to ${high}`,
  wrong: 'This limit was not accepted.',
};

const PROFILE = '/portal/paciente/perfil';

/** /portal/paciente/perfil/limites: the range that the person agreed with their doctor. */
export function LimitsPage() {
  const t = useCopy({ pt, en });
  const patient = useGet<Patient>('/v1/me/patient');
  return (
    <div className="page page--narrow">
      <PageHead title={t.title} back={{ to: PROFILE, label: t.back }} />
      <Loaded query={patient}>{(data) => <LimitsForm patient={data} />}</Loaded>
    </div>
  );
}

function LimitsForm({ patient }: { patient: Patient }) {
  const t = useCopy({ pt, en });
  const toast = useToast();
  const navigate = useNavigate();
  // Everything that has a colour or a percentage depends on these two.
  const send = useSend<Patient>(['/v1/me/patient', '/v1/me/stats', '/v1/me/glucose-readings']);
  const check = useLimitsCheck(patient.critical_high_mg_dl);
  const { ref, field, onSubmit, showServerErrors } = useForm(
    { target_min_mg_dl: String(patient.target_min_mg_dl), target_max_mg_dl: String(patient.target_max_mg_dl) },
    check,
  );

  return (
    <form
      ref={ref}
      className="sheet form"
      noValidate
      onSubmit={onSubmit((v) =>
        send.mutate(
          { method: 'PATCH', path: '/v1/me/patient', body: { target_min_mg_dl: Number(v.target_min_mg_dl), target_max_mg_dl: Number(v.target_max_mg_dl) } },
          {
            onSuccess: () => {
              toast(t.saved(v.target_min_mg_dl, v.target_max_mg_dl));
              void navigate(PROFILE);
            },
            onError: (error) => showServerErrors(error, t.wrong),
          },
        ),
      )}
    >
      <LimitsFields low={field('target_min_mg_dl')} high={field('target_max_mg_dl')} />
      <FormError error={send.error} />
      <Button type="submit" large busy={send.isPending}>
        {t.save}
      </Button>
    </form>
  );
}
