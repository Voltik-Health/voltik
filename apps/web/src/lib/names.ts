const TITLES = new Set(['Dr', 'Dra', 'Enf.ª', 'Nurse']);

/** 'Dra. Ana Ribeiro' is AR: the first and the last name, without titles. */
export function initialsOf(name: string): string {
  const parts = name.split(' ').filter((p) => p && p[0] === p[0]!.toUpperCase() && !p.endsWith('.') && !TITLES.has(p));
  if (parts.length < 2) return (parts[0] ?? name).slice(0, 2).toUpperCase();
  return parts[0]![0]! + parts.at(-1)![0]!;
}

export const firstName = (name: string): string => name.trim().split(' ')[0] ?? name;

/** 'Fátima' and 'fatima' are the same when someone searches. */
export const plain = (text: string): string => text.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
