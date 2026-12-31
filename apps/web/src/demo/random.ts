// Numbers that look random but are always the same for the same text, so every
// reload, and every page, shows the same past.

function hash(text: string, seed = 0x811c9dc5): number {
  let h = seed;
  for (let i = 0; i < text.length; i++) h = Math.imul(h ^ text.charCodeAt(i), 0x01000193);
  h = Math.imul(h ^ (h >>> 15), 0x2c1b3c6d);
  return (h ^ (h >>> 13)) >>> 0;
}

/** From 0 to 1. */
export const chance = (text: string): number => hash(text) / 2 ** 32;

/** One item of a list. */
export const pick = <T>(list: readonly T[], text: string): T => list[Math.floor(chance(text) * list.length)]!;

/** An id with the shape of a UUID. */
export function idOf(text: string): string {
  const hex = [1, 2, 3, 4].map((n) => hash(text, n * 0x9e3779b1).toString(16).padStart(8, '0')).join('');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-4${hex.slice(13, 16)}-8${hex.slice(17, 20)}-${hex.slice(20, 32)}`;
}
