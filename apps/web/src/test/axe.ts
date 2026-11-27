import axe from 'axe-core';

/** Runs axe on a rendered container. Colour contrast needs real layout, so it is checked in the browser (Lighthouse), not here. */
export async function axeViolations(container: Element) {
  const result = await axe.run(container, {
    rules: { 'color-contrast': { enabled: false } },
  });
  return result.violations.map((v) => `${v.id}: ${v.help} (${v.nodes.length})`);
}
