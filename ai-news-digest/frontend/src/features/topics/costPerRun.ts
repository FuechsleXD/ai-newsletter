import { useCosts } from '@/api/queries'
import { todayIso } from '@/lib/format'

/** Average cost per run of each topic over the last 90 days (estimate for the next run). */
export function useCostPerRun() {
  const costs = useCosts(todayIso(-90), todayIso(), 'topic')
  const byTopic = new Map<string, number>()
  for (const row of costs.data?.rows ?? []) {
    if (row.key && row.runs && row.runs > 0 && row.costUsd !== undefined) {
      byTopic.set(row.key, row.costUsd / row.runs)
    }
  }
  return byTopic
}
