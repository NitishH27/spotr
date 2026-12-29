import { Route, Routes } from 'react-router'
import CheckInsPage from '../attendance/CheckInsPage'
import FeesPage from '../fees/FeesPage'
import GymSettingsPage from '../gym/GymSettingsPage'
import MemberEditPage from '../members/MemberEditPage'
import MemberNewPage from '../members/MemberNewPage'
import MemberPage from '../members/MemberPage'
import MembersPage from '../members/MembersPage'
import PlanFormPage from '../plans/PlanFormPage'
import PlansPage from '../plans/PlansPage'
import { useIsOwner } from '../auth/api'
import TrainersPage from '../trainers/TrainersPage'
import LeadsPage from '../leads/LeadsPage'
import AppShell from './AppShell'
import DashboardHome from './DashboardHome'
import MorePage from './MorePage'
import TrainerHome from './TrainerHome'

/** Everything under /app. Loaded lazily, so sign-in pages (and later member pages) don't download the dashboard. */
export default function AppRoutes() {
  return (
    <Routes>
      <Route element={<AppShell />}>
        <Route index element={<Home />} />
        <Route path="more" element={<MorePage />} />
        <Route path="settings/gym" element={<GymSettingsPage />} />
        <Route path="members" element={<MembersPage />} />
        <Route path="members/new" element={<MemberNewPage />} />
        <Route path="members/:id" element={<MemberPage />} />
        <Route path="members/:id/edit" element={<MemberEditPage />} />
        <Route path="plans" element={<PlansPage />} />
        <Route path="fees" element={<FeesPage />} />
        <Route path="checkins" element={<CheckInsPage />} />
        <Route path="trainers" element={<TrainersPage />} />
        <Route path="leads" element={<LeadsPage />} />
        <Route path="plans/new" element={<PlanFormPage />} />
        <Route path="plans/:id" element={<PlanFormPage />} />
      </Route>
    </Routes>
  )
}

/** Owners get the gym dashboard; trainers get "my clients" (PRD-006 Q12). */
function Home() {
  return useIsOwner() ? <DashboardHome /> : <TrainerHome />
}
