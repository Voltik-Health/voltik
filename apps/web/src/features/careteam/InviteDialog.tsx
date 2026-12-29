import { useState } from 'react';

import type { CareInvite, CareInviteCreate, CarePermission } from '../../api/types';
import { Button } from '../../components/ui/Button';
import { Dialog } from '../../components/ui/Dialog';
import { ChoiceField, SelectField } from '../../components/ui/Field';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useSend } from '../portal/data';
import { FormError } from '../portal/FormError';
import { InviteMessage } from './InviteMessage';
import { INVITES } from './paths';
import { permissionTexts, relationOptions } from './texts';

const pt = {
  title: 'Convidar alguém',
  who: 'Quem quer convidar?',
  family: 'Familiar ou cuidador',
  familyAbout: 'Escolhe o que essa pessoa pode ver',
  professional: 'Profissional de saúde',
  professionalAbout: 'Tem de ter conta de profissional na Voltik',
  relation: 'O que é seu? (opcional)',
  choose: 'Escolher',
  what: 'O que pode ver?',
  create: 'Criar código',
};
const en: typeof pt = {
  title: 'Invite someone',
  who: 'Who do you want to invite?',
  family: 'Relative or carer',
  familyAbout: 'You choose what they can see',
  professional: 'Health professional',
  professionalAbout: 'Needs a professional account on Voltik',
  relation: 'How do you know them? (optional)',
  choose: 'Choose',
  what: 'What can they see?',
  create: 'Create code',
};

/** Who and what they will see; then the code. Whoever has the code can see the data, so it only exists when it is asked for. */
export function InviteDialog({ onClose }: { onClose: () => void }) {
  const t = useCopy({ pt, en });
  const permissions = useCopy(permissionTexts);
  const locale = useLocale();
  const send = useSend<CareInvite>([INVITES]);
  const [type, setType] = useState<CareInvite['invite_type']>('caregiver');
  const [relation, setRelation] = useState('');
  const [level, setLevel] = useState<CarePermission>('alerts_and_values');

  function create() {
    // A professional sees everything: the API refuses a level in their invitation.
    const body: CareInviteCreate = type === 'caregiver' ? { invite_type: type, permission_level: level, relationship: relation || null } : { invite_type: type };
    send.mutate({ method: 'POST', path: INVITES, body });
  }

  return (
    <Dialog title={t.title} onClose={onClose}>
      {send.data ? (
        <InviteMessage invite={send.data} />
      ) : (
        <form
          className="form"
          onSubmit={(event) => {
            event.preventDefault();
            create();
          }}
        >
          <ChoiceField
            label={t.who}
            name="invite_type"
            value={type}
            onChange={setType}
            options={[
              { value: 'caregiver', label: t.family, detail: t.familyAbout },
              { value: 'health_professional', label: t.professional, detail: t.professionalAbout },
            ]}
          />
          {type === 'caregiver' ? (
            <>
              <SelectField label={t.relation} name="relationship" empty={t.choose} value={relation} onChange={setRelation} options={relationOptions(locale)} />
              <ChoiceField
                label={t.what}
                name="permission_level"
                value={level}
                onChange={setLevel}
                options={(Object.keys(permissions) as CarePermission[]).map((value) => ({ value, label: permissions[value].name, detail: permissions[value].invite }))}
              />
            </>
          ) : (
            <p>{permissions.full_access.sees}</p>
          )}
          <FormError error={send.error} />
          <Button type="submit" large busy={send.isPending}>
            {t.create}
          </Button>
        </form>
      )}
    </Dialog>
  );
}
