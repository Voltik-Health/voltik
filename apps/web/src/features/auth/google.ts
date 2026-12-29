// Google Identity Services: Google's own button, that gives an ID token to the page.
// https://developers.google.com/identity/gsi/web/reference/js-reference
type GoogleIdentity = {
  initialize(options: { client_id: string; callback: (answer: { credential: string }) => void }): void;
  renderButton(
    parent: HTMLElement,
    options: { theme: 'outline' | 'filled_black'; shape: 'pill'; size: 'large'; text: 'continue_with'; width: number; locale: string },
  ): void;
};

declare global {
  interface Window {
    google?: { accounts: { id: GoogleIdentity } };
  }
}

let loading: Promise<GoogleIdentity> | null = null;

/** Loads Google's script the first time a sign-in page opens. The other pages never ask Google for anything. */
export function loadGoogle(): Promise<GoogleIdentity> {
  loading ??= new Promise((resolve, reject) => {
    const script = document.createElement('script');
    script.src = 'https://accounts.google.com/gsi/client';
    script.async = true;
    script.onload = () => resolve(window.google!.accounts.id);
    script.onerror = () => {
      loading = null; // the next try starts again
      script.remove();
      reject(new Error('The script of Google did not load'));
    };
    document.head.append(script);
  });
  return loading;
}
