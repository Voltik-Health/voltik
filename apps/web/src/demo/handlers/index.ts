import { accountHandlers } from './account';
import { careHandlers } from './care';
import { diaryHandlers } from './diary';
import { glucoseHandlers } from './glucose';
import { reportHandlers } from './reports';
import { telemedicineHandlers } from './telemedicine';

/** The demo API: every endpoint the portal calls. */
export const handlers = [...accountHandlers, ...glucoseHandlers, ...diaryHandlers, ...reportHandlers, ...careHandlers, ...telemedicineHandlers];
