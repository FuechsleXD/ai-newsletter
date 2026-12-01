import { Suspense, useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Outlet, useLocation } from 'react-router'
import { TableSkeleton } from '@/components/states'
import { Sheet, SheetContent, SheetDescription, SheetTitle } from '@/components/ui/sheet'
import { cn } from '@/lib/utils'
import { Header } from './Header'
import { Sidebar } from './Sidebar'

const COLLAPSED_KEY = 'newsdigest.sidebarCollapsed'

function readCollapsed() {
  try {
    return window.localStorage.getItem(COLLAPSED_KEY) === 'true'
  } catch {
    return false
  }
}

/** Header on top, sidebar left, content at most 1280 px wide (docs/08-ui-design.md, section 5). */
export function Layout() {
  const { t } = useTranslation()
  const [collapsed, setCollapsed] = useState(readCollapsed)
  const [mobileOpen, setMobileOpen] = useState(false)
  const location = useLocation()

  useEffect(() => {
    try {
      window.localStorage.setItem(COLLAPSED_KEY, String(collapsed))
    } catch {
      // private window
    }
  }, [collapsed])

  // Back to the top on every page change, the main area gets the focus for screen readers
  const path = location.pathname
  useEffect(() => {
    window.scrollTo(0, 0)
    document.getElementById('main')?.focus({ preventScroll: true })
    document.documentElement.dataset.page = path
  }, [path])

  return (
    <div className="min-h-screen">
      <a
        href="#main"
        className="sr-only focus:not-sr-only focus:fixed focus:top-2 focus:left-2 focus:z-50 focus:rounded-md focus:bg-primary focus:px-3 focus:py-2 focus:text-on-primary"
      >
        {t('nav.skipToContent')}
      </a>
      <Header onToggleSidebar={() => setCollapsed((value) => !value)} onOpenMobileNav={() => setMobileOpen(true)} />
      <div className="flex">
        <aside
          className={cn(
            'sticky top-20 hidden h-[calc(100vh-5rem)] shrink-0 overflow-y-auto border-r border-border bg-chrome transition-[width] md:block',
            collapsed ? 'w-16' : 'w-60',
          )}
        >
          <Sidebar collapsed={collapsed} />
        </aside>
        <Sheet open={mobileOpen} onOpenChange={setMobileOpen}>
          <SheetContent side="left" className="w-64 border-border bg-chrome p-0">
            <SheetTitle className="sr-only">{t('nav.main')}</SheetTitle>
            <SheetDescription className="sr-only">{t('nav.main')}</SheetDescription>
            <Sidebar onNavigate={() => setMobileOpen(false)} />
          </SheetContent>
        </Sheet>
        <main id="main" tabIndex={-1} className="min-w-0 flex-1 px-4 py-6 outline-none md:px-8">
          <div className="mx-auto max-w-7xl">
            <Suspense fallback={<TableSkeleton />}>
              <Outlet />
            </Suspense>
          </div>
        </main>
      </div>
    </div>
  )
}
