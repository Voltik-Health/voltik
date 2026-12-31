// The button that changes between the light and the dark theme.
// The choice is kept under the same name as on the rest of the site.
const page = document.documentElement;
const system = matchMedia('(prefers-color-scheme: dark)');

/** What the person chose or, without a choice, what the computer uses. */
const current = () => page.dataset.theme ?? (system.matches ? 'dark' : 'light');

export function startTheme(button) {
  function show() {
    const next = current() === 'dark' ? 'light' : 'dark';
    button.dataset.next = next;
    button.setAttribute('aria-label', next === 'dark' ? 'Mudar para o tema escuro' : 'Mudar para o tema claro');
  }

  button.addEventListener('click', () => {
    page.dataset.theme = button.dataset.next;
    try {
      localStorage.setItem('voltik-theme', button.dataset.next);
    } catch {
      // The browser may refuse to keep it: the theme changes all the same.
    }
    show();
  });

  system.addEventListener('change', show);
  show();
  button.hidden = false;
}
