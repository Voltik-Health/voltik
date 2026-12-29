import { createContext, use } from 'react';

/** Shows a message at the bottom of the page for a few seconds. ToastProvider gives the real one. */
export const ToastContext = createContext<(message: string) => void>(() => {});

/** `const toast = useToast(); toast('Refeição guardada')`. */
export const useToast = () => use(ToastContext);
