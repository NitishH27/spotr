import { Route, Routes } from 'react-router'
import GymSettingsPage from '../gym/GymSettingsPage'
import AppShell from './AppShell'
import DashboardHome from './DashboardHome'
import MorePage from './MorePage'

/** Everything under /app. Loaded lazily, so sign-in pages (and later member pages) don't download the dashboard. */
export default function AppRoutes() {
  return (
    <Routes>
      <Route element={<AppShell />}>
        <Route index element={<DashboardHome />} />
        <Route path="more" element={<MorePage />} />
        <Route path="settings/gym" element={<GymSettingsPage />} />
      </Route>
    </Routes>
  )
}
