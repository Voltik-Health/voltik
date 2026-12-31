import { useEffect, useState } from 'react';
import { Navigate } from 'react-router';

import { clearChoice, readChoice } from '../auth/choice';
import { useMe } from '../session/sessionContext';
import { lastArea } from './areas';
import { firstPage } from './firstPage';

/** /portal: sends each person to their own part. */
export function PortalEntry() {
  const me = useMe();
  // Read once: what was chosen when signing up is only for the first time.
  const [choice] = useState(readChoice);
  useEffect(clearChoice, []);
  return <Navigate to={firstPage(me, choice, lastArea())} state={choice} replace />;
}
