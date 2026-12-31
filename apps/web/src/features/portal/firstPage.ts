import type { Me } from '../../api/types';
import type { Choice } from '../auth/choice';
import type { RoleId } from '../auth/roles';
import { areasOf, type AreaId } from './areas';

const AREA_OF: Record<RoleId, AreaId> = { paciente: 'paciente', cuidador: 'cuidador', profissional: 'clinico' };
/** Where each profile starts, for whoever does not have it yet. */
export const START_OF: Record<RoleId, string> = { paciente: '/portal/comecar/paciente', cuidador: '/portal/convite', profissional: '/portal/comecar/profissional' };

/** Where someone who just came in goes: what they said when signing up comes first, then what they used last. */
export function firstPage(me: Me, { role, code }: Choice, last: string | null): string {
  const mine = areasOf(me).map((area) => area.id);
  if (role && (!mine.includes(AREA_OF[role]) || (role === 'cuidador' && code))) return START_OF[role];
  if (!mine.length) return '/portal/comecar';
  return `/portal/${mine.find((id) => id === last) ?? mine[0]}`;
}
