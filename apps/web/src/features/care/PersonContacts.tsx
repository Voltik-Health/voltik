import type { EmergencyContactList } from '../../api/types';
import { PhoneIcon } from '../../components/icons';
import { Loaded } from '../../components/ui/states';
import { phoneText } from '../../lib/person';
import { relationText } from '../careteam/texts';
import { useCopy, useLocale } from '../i18n/useLocale';
import { useGet } from '../portal/data';

const copy = {
  pt: { title: 'Contactos de emergência', none: 'Esta pessoa ainda não tem contactos de emergência.', call: 'Ligar a' },
  en: { title: 'Emergency contacts', none: 'This person has no emergency contacts yet.', call: 'Call' },
};

/** Whom to call about a followed person, in the order they chose. */
export function PersonContacts({ path }: { path: string }) {
  const t = useCopy(copy);
  const locale = useLocale();
  const contacts = useGet<EmergencyContactList>(path);
  return (
    <section className="block" aria-labelledby="contacts">
      <h2 id="contacts">{t.title}</h2>
      <Loaded query={contacts} isEmpty={({ items }) => items.length === 0} empty={<p className="muted">{t.none}</p>}>
        {({ items }) => (
          <ol className="rows">
            {items.map((contact) => (
              <li key={contact.id} className="row">
                <span className="row__text">
                  <strong>{contact.full_name}</strong>
                  <span>{[contact.relationship && relationText(contact.relationship, locale), phoneText(contact.phone)].filter(Boolean).join(', ')}</span>
                </span>
                <a className="round" href={`tel:${contact.phone}`} aria-label={`${t.call} ${contact.full_name}`}>
                  <PhoneIcon />
                </a>
              </li>
            ))}
          </ol>
        )}
      </Loaded>
    </section>
  );
}
