import type { Location } from 'react-router';

/**
 * The name under which the router keeps the place where a page was left. Every page opened
 * by its address has the key "default", so the end of one page was also the place where the
 * next one opened, in the same tab. Those go by their path; moving inside the site does not
 * change.
 */
export function scrollKey({ key, pathname }: Location) {
  return key === 'default' ? pathname : key;
}
