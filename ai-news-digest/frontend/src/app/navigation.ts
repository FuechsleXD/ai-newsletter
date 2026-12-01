import type { LucideIcon } from 'lucide-react'
import { CalendarClock, Coins, Cpu, LayoutDashboard, Mail, PlayCircle, Tags, Workflow } from 'lucide-react'

export interface NavItem {
  to: string
  labelKey: string
  icon: LucideIcon
  /** Opens outside the app in a new tab (CIB seven Cockpit). */
  external?: boolean
  adminOnly?: boolean
}

export interface NavGroup {
  labelKey?: string
  items: NavItem[]
}

/** Sidebar of docs/08-ui-design.md, section 5. */
export const NAVIGATION: NavGroup[] = [
  {
    items: [
      { to: '/', labelKey: 'nav.dashboard', icon: LayoutDashboard },
      { to: '/topics', labelKey: 'nav.topics', icon: Tags },
      { to: '/runs', labelKey: 'nav.runs', icon: PlayCircle },
      { to: '/costs', labelKey: 'nav.costs', icon: Coins },
    ],
  },
  {
    labelKey: 'nav.settings',
    items: [
      { to: '/schedules', labelKey: 'nav.schedules', icon: CalendarClock },
      { to: '/models', labelKey: 'nav.models', icon: Cpu },
      { to: '/recipients', labelKey: 'nav.recipients', icon: Mail },
    ],
  },
  {
    labelKey: 'nav.operations',
    items: [{ to: '/bpm/', labelKey: 'nav.processes', icon: Workflow, external: true, adminOnly: true }],
  },
]

/** Title of the current page for the header (left side). */
export function pageTitleKey(pathname: string): string {
  if (pathname === '/') return 'nav.dashboard'
  for (const group of NAVIGATION) {
    for (const item of group.items) {
      if (item.to !== '/' && pathname.startsWith(item.to)) return item.labelKey
    }
  }
  return 'nav.dashboard'
}
