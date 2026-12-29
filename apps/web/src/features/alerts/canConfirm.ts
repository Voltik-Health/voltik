import type { Alert } from '../../api/types';

/**
 * Only the people that Voltik warned can say 'Já vi'. A clinician is not one of them.
 * A caregiver is, but not for what happened before the invitation, nor for the sensor.
 */
export const canConfirm = (alert: Alert, userId: string): boolean =>
  alert.ack_status === 'pending' && alert.recipients.some((recipient) => recipient.user_id === userId);
