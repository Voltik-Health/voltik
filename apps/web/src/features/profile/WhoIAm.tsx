import { Avatar } from '../../components/ui/Avatar';
import { useMe } from '../session/sessionContext';

/** The name and the email of whoever is signed in. */
export function WhoIAm() {
  const me = useMe();
  return (
    <div className="row">
      <Avatar name={me.full_name} />
      <span className="row__text">
        <strong>{me.full_name}</strong>
        <span>{me.email}</span>
      </span>
    </div>
  );
}
