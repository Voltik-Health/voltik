import type { RoleId } from './roles';

/** What the person said before signing in: how they will use Voltik, a code they were given, and the page they wanted. */
export type Choice = { role?: RoleId; code?: string; from?: string };

const KEY = 'voltik-choice';

// Google and Microsoft sign in on their own pages, so this waits in the storage of the tab.
export function saveChoice(choice: Choice): void {
  sessionStorage.setItem(KEY, JSON.stringify(choice));
}

export function readChoice(): Choice {
  try {
    return (JSON.parse(sessionStorage.getItem(KEY) ?? 'null') as Choice | null) ?? {};
  } catch {
    return {};
  }
}

export function clearChoice(): void {
  sessionStorage.removeItem(KEY);
}
