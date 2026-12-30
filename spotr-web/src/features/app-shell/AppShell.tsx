import { Outlet } from 'react-router'
import Wordmark from '../../components/Wordmark'
import { useBrandColours } from '../../lib/useBrandColours'
import { useMe } from '../auth/api'
import NavItems from './NavItems'

/** Owner dashboard frame: 240px sidebar from 1024px, bottom nav below (THEME.md §4). */
export default function AppShell() {
  const me = useMe().data
  useBrandColours(me?.staff.colours, me?.gym?.colours) // PRD-010: personal over the gym's
  return (
    <div className="min-h-dvh lg:flex">
      <aside className="hidden print:hidden lg:fixed lg:inset-y-0 lg:flex lg:w-60 lg:flex-col lg:gap-8 lg:border-e lg:border-line lg:px-4 lg:py-6">
        <div className="px-3">
          <Wordmark size="sm" />
        </div>
        <nav aria-label="main">
          <NavItems layout="sidebar" />
        </nav>
      </aside>

      <header className="flex h-14 items-center px-4 lg:hidden print:hidden">
        <Wordmark size="sm" />
      </header>

      <main className="mx-auto w-full max-w-7xl px-4 pt-4 pb-28 md:px-6 lg:ms-60 lg:px-10 lg:pt-10 lg:pb-10 print:m-0 print:p-0">
        <Outlet />
      </main>

      <nav
        aria-label="main"
        className="fixed inset-x-0 bottom-0 border-t border-line bg-ink/95 pb-[env(safe-area-inset-bottom)] backdrop-blur lg:hidden print:hidden"
      >
        <NavItems layout="bottom" />
      </nav>
    </div>
  )
}
