import { useState } from 'react';
import { useNavigate } from 'react-router';

import type { FollowedPatient, FollowedPatientList } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { ConfirmDialog } from '../../components/ui/Dialog';
import { useToast } from '../../components/ui/useToast';
import { useCopy } from '../i18n/useLocale';
import { useGet, useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { useMe, useSession } from '../session/sessionContext';
import { HOME, PEOPLE } from './paths';

const pt = {
  stop: 'Deixar de acompanhar',
  ask: (name: string) => `Deixar de acompanhar ${name}?`,
  about: 'Deixa de ver os dados e de receber os alertas desta pessoa. Para voltar, precisa de um novo convite.',
  yes: 'Sim, deixar de acompanhar',
  done: (name: string) => `Já não acompanha ${name}`,
};
const en: typeof pt = {
  stop: 'Stop following',
  ask: (name) => `Stop following ${name}?`,
  about: 'You will stop seeing this person’s data and getting their alerts. To come back, you need a new invitation.',
  yes: 'Yes, stop following',
  done: (name) => `You no longer follow ${name}`,
};

/** The caregiver leaves. Whoever follows nobody else is not a caregiver any more. */
export function StopFollowing({ person }: { person: FollowedPatient }) {
  const t = useCopy({ pt, en });
  const me = useMe();
  const { updateMe } = useSession();
  const navigate = useNavigate();
  const toast = useToast();
  const others = useGet<FollowedPatientList>(PEOPLE).data?.items.filter((p) => p.link_id !== person.link_id) ?? [];
  const send = useSend(['/v1/caregiving']);
  const [asking, setAsking] = useState(false);

  function stop() {
    send.mutate(
      { method: 'DELETE', path: `/v1/caregiving/${person.link_id}` },
      {
        onSuccess: () => {
          toast(t.done(person.full_name));
          void navigate(others.length ? HOME : '/portal');
          if (!others.length) updateMe({ ...me, profile_types: me.profile_types.filter((type) => type !== 'caregiver') });
        },
      },
    );
  }

  return (
    <>
      <div className="actions">
        <Button look="soft" onClick={() => setAsking(true)}>
          {t.stop}
        </Button>
      </div>
      {asking && (
        <ConfirmDialog title={t.ask(person.full_name)} yes={t.yes} onYes={stop} busy={send.isPending} onClose={() => setAsking(false)}>
          <p>{t.about}</p>
          <FormError error={send.error} />
        </ConfirmDialog>
      )}
    </>
  );
}
