import { LogIn, LogOut, Menu, Moon, PanelLeft, Sun, UserRound } from 'lucide-react'
import { useAuth } from 'react-oidc-context'
import { useTranslation } from 'react-i18next'
import { Link, useLocation } from 'react-router'
import logo from '@/assets/logo-header.webp'
import { Button } from '@/components/ui/button'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { changeLanguage, type Language } from '@/i18n'
import { cn } from '@/lib/utils'
import { signIn, signOut, useCurrentUser } from './auth'
import { pageTitleKey } from './navigation'
import { useTheme } from './theme'

/** Two-part switch (moon/sun, DE/EN): the active part is highlighted. */
function Segmented<T extends string>({
  label,
  value,
  options,
  onChange,
}: {
  label: string
  value: T
  options: { value: T; label: React.ReactNode; title: string }[]
  onChange: (value: T) => void
}) {
  return (
    <fieldset className="m-0 flex min-w-0 overflow-hidden rounded-md border border-border p-0">
      <legend className="sr-only">{label}</legend>
      {options.map((option) => (
        <button
          key={option.value}
          type="button"
          title={option.title}
          aria-label={option.title}
          aria-pressed={value === option.value}
          onClick={() => onChange(option.value)}
          className={cn(
            'flex h-8 min-w-9 items-center justify-center px-2 text-xs font-medium transition-colors',
            value === option.value ? 'bg-nav-active text-nav-active-text' : 'text-text-muted hover:bg-hover',
          )}
        >
          {option.label}
        </button>
      ))}
    </fieldset>
  )
}

function ThemeSwitch() {
  const { t } = useTranslation()
  const [theme, setTheme] = useTheme()
  return (
    <Segmented
      label={t('header.theme')}
      value={theme}
      onChange={setTheme}
      options={[
        { value: 'dark', label: <Moon className="size-4" aria-hidden="true" />, title: t('header.dark') },
        { value: 'light', label: <Sun className="size-4" aria-hidden="true" />, title: t('header.light') },
      ]}
    />
  )
}

function LanguageSwitch() {
  const { t, i18n } = useTranslation()
  return (
    <Segmented<Language>
      label={t('header.language')}
      value={i18n.language === 'en' ? 'en' : 'de'}
      onChange={changeLanguage}
      options={[
        { value: 'de', label: 'DE', title: 'Deutsch' },
        { value: 'en', label: 'EN', title: 'English' },
      ]}
    />
  )
}

/**
 * Header (docs/08-ui-design.md, section 5): left the sidebar button and page name, in the middle
 * the whole logo, right theme, language, user and sign in/out. Below 768 px the switches move into
 * the user menu.
 */
export function Header({
  onToggleSidebar,
  onOpenMobileNav,
}: {
  onToggleSidebar?: () => void
  onOpenMobileNav?: () => void
}) {
  const { t } = useTranslation()
  const auth = useAuth()
  const user = useCurrentUser()
  const location = useLocation()
  const [theme, setTheme] = useTheme()
  const { i18n } = useTranslation()

  return (
    <header className="sticky top-0 z-30 grid h-16 grid-cols-[1fr_auto_1fr] items-center gap-2 border-b border-border bg-chrome px-3 md:h-20 md:px-4">
      <div className="flex min-w-0 items-center gap-2">
        {user && (
          <>
            <Button
              variant="ghost"
              size="icon"
              className="md:hidden"
              onClick={onOpenMobileNav}
              aria-label={t('header.openMenu')}
            >
              <Menu />
            </Button>
            <Button
              variant="ghost"
              size="icon"
              className="hidden md:inline-flex"
              onClick={onToggleSidebar}
              aria-label={t('header.toggleSidebar')}
            >
              <PanelLeft />
            </Button>
            <span className="hidden truncate text-text-muted sm:inline">{t(pageTitleKey(location.pathname))}</span>
          </>
        )}
      </div>

      <Link to="/" aria-label={t('header.home')} className="justify-self-center rounded-md">
        <img src={logo} alt="AI News Digest" className="h-12 w-auto md:h-19" width={360} height={240} />
      </Link>

      <div className="flex items-center justify-end gap-2">
        <div className="hidden items-center gap-2 md:flex">
          <ThemeSwitch />
          <LanguageSwitch />
          {user && (
            <span className="hidden items-center gap-1.5 text-text-muted lg:flex">
              <UserRound className="size-4" aria-hidden="true" />
              <span className="max-w-40 truncate">{user.name}</span>
              <span className="rounded-sm bg-nav-active px-1.5 py-0.5 text-xs font-medium text-nav-active-text">
                {user.isAdmin ? 'ADMIN' : user.roles.includes('VIEWER') ? 'VIEWER' : t('header.noRole')}
              </span>
            </span>
          )}
          {user ? (
            <Button variant="outline" size="sm" onClick={() => signOut(auth)}>
              <LogOut aria-hidden="true" />
              {t('header.signOut')}
            </Button>
          ) : (
            <Button size="sm" onClick={() => signIn(auth)}>
              <LogIn aria-hidden="true" />
              {t('header.signIn')}
            </Button>
          )}
        </div>

        <div className="md:hidden">
          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <Button variant="ghost" size="icon" aria-label={t('header.userMenu')}>
                <UserRound />
              </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="w-56">
              {user && (
                <>
                  <DropdownMenuLabel className="truncate">
                    {user.name} · {user.isAdmin ? 'ADMIN' : 'VIEWER'}
                  </DropdownMenuLabel>
                  <DropdownMenuSeparator />
                </>
              )}
              <DropdownMenuItem onSelect={() => setTheme(theme === 'dark' ? 'light' : 'dark')}>
                {theme === 'dark' ? <Sun aria-hidden="true" /> : <Moon aria-hidden="true" />}
                {theme === 'dark' ? t('header.light') : t('header.dark')}
              </DropdownMenuItem>
              <DropdownMenuItem onSelect={() => changeLanguage(i18n.language === 'en' ? 'de' : 'en')}>
                {i18n.language === 'en' ? 'Deutsch' : 'English'}
              </DropdownMenuItem>
              <DropdownMenuSeparator />
              {user ? (
                <DropdownMenuItem onSelect={() => signOut(auth)}>
                  <LogOut aria-hidden="true" />
                  {t('header.signOut')}
                </DropdownMenuItem>
              ) : (
                <DropdownMenuItem onSelect={() => signIn(auth)}>
                  <LogIn aria-hidden="true" />
                  {t('header.signIn')}
                </DropdownMenuItem>
              )}
            </DropdownMenuContent>
          </DropdownMenu>
        </div>
      </div>
    </header>
  )
}
