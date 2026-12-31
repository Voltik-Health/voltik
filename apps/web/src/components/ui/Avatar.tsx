import { initialsOf } from '../../lib/names';

/** The initials of a person. The name is always written beside it. */
export function Avatar({ name, small = false }: { name: string; small?: boolean }) {
  return (
    <span className={`avatar ${small ? 'avatar--small' : ''}`.trim()} aria-hidden>
      {initialsOf(name)}
    </span>
  );
}
