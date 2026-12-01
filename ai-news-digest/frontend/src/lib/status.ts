import type { RunStatus } from '@/api/queries'

/** All run statuses in the order of the filter list. */
export const RUN_STATUSES: RunStatus[] = ['RUNNING', 'COMPLETED', 'NO_NEWS', 'FAILED', 'SKIPPED_BUDGET', 'CANCELLED']
