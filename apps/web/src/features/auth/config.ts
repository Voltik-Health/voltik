// The Voltik web app at each provider. These identifiers are public: they show in
// the address of every sign-in page. What protects them is the list of addresses
// each provider accepts (README, "Sign-in"). Another app can be used with the
// variables VITE_GOOGLE_CLIENT_ID and VITE_MICROSOFT_CLIENT_ID.
export const GOOGLE_CLIENT_ID: string =
  import.meta.env.VITE_GOOGLE_CLIENT_ID ?? '844128850436-n155rsump0714i9qc5or1gi4i61jg5f5.apps.googleusercontent.com';
export const MICROSOFT_CLIENT_ID: string = import.meta.env.VITE_MICROSOFT_CLIENT_ID ?? '98a9cef3-d596-4b2f-9363-d1c9d83226f4';
