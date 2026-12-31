import { useNavigate } from 'react-router';

import { useSession } from '../session/sessionContext';
import { queryClient } from './queryClient';

/** Signs out and goes to the first page of the site. */
export function useSignOut() {
  const { signOut } = useSession();
  const navigate = useNavigate();
  return async () => {
    // The page first: a page of the portal without a session would ask to sign in again.
    await navigate('/');
    signOut();
    queryClient.clear();
  };
}
