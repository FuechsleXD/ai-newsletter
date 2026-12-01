import { ExternalLink } from 'lucide-react'
import { useTranslation } from 'react-i18next'
import { NavLink } from 'react-router'
import { cn } from '@/lib/utils'
import { useIsAdmin } from './auth'
import { NAVIGATION, type NavItem } from './navigation'

function Item({ item, collapsed, onNavigate }: { item: NavItem; collapsed: boolean; onNavigate?: () => void }) {
  const { t } = useTranslation()
  const label = t(item.labelKey)
  const base =
    'flex h-9 items-center gap-3 rounded-md px-2.5 text-text-muted transition-colors hover:bg-hover hover:text-text'
  const content = (
    <>
      <item.icon className="size-4.5 shrink-0" aria-hidden="true" />
      {!collapsed && <span className="truncate">{label}</span>}
      {!collapsed && item.external && <ExternalLink className="ml-auto size-3.5" aria-label={t('nav.newTab')} />}
    </>
  )
  if (item.external) {
    // The engine webapp has its own login and layout: new tab, no iframe (docs/07-frontend.md)
    return (
      <a href={item.to} target="_blank" rel="noopener" className={base} title={collapsed ? label : undefined}>
        {content}
      </a>
    )
  }
  return (
    <NavLink
      to={item.to}
      end={item.to === '/'}
      onClick={onNavigate}
      title={collapsed ? label : undefined}
      className={({ isActive }) =>
        cn(
          base,
          isActive && 'bg-nav-active font-medium text-nav-active-text hover:bg-nav-active hover:text-nav-active-text',
        )
      }
    >
      {content}
    </NavLink>
  )
}

/** Sidebar (240 px, 64 px collapsed); the "Betrieb" group only for ADMIN. */
export function Sidebar({ collapsed = false, onNavigate }: { collapsed?: boolean; onNavigate?: () => void }) {
  const { t } = useTranslation()
  const isAdmin = useIsAdmin()
  return (
    <nav aria-label={t('nav.main')} className="flex h-full flex-col gap-1 p-3">
      {NAVIGATION.map((group, index) => {
        const items = group.items.filter((item) => !item.adminOnly || isAdmin)
        if (items.length === 0) return null
        return (
          <div key={group.labelKey ?? index} className={cn('flex flex-col gap-0.5', index > 0 && 'mt-4')}>
            {group.labelKey && !collapsed && (
              <p className="px-2.5 pb-1 text-xs font-medium tracking-wide text-text-muted uppercase">
                {t(group.labelKey)}
              </p>
            )}
            {group.labelKey && collapsed && <div className="mx-2 mb-1 border-t border-border" />}
            {items.map((item) => (
              <Item key={item.to} item={item} collapsed={collapsed} onNavigate={onNavigate} />
            ))}
          </div>
        )
      })}
      <p className={cn('mt-auto px-2.5 pt-4 font-mono text-xs text-text-muted', collapsed && 'hidden')}>
        v{__APP_VERSION__} · {__APP_COMMIT__}
      </p>
    </nav>
  )
}
