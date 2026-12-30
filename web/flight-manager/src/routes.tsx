import { Route, Routes } from 'react-router';
import { RequireAuth, RequireSignedOut } from './auth/guards';
import LoginPage from './auth/LoginPage';
import RegisterPage from './auth/RegisterPage';
import Layout from './components/Layout';
import NotFoundPage from './components/NotFoundPage';
import CrewPage from './features/admin/crew/CrewPage';
import ScheduleCreatePage from './features/admin/schedules/ScheduleCreatePage';
import ScheduleDetailPage from './features/admin/schedules/ScheduleDetailPage';
import SchedulesPage from './features/admin/schedules/SchedulesPage';
import BookingDetailPage from './features/bookings/BookingDetailPage';
import BookingsPage from './features/bookings/BookingsPage';
import CheckoutPage from './features/checkout/CheckoutPage';
import PassengersPage from './features/passengers/PassengersPage';
import SearchPage from './features/search/SearchPage';

function PlaceholderPage({ title }: { title: string }) {
  return (
    <section className="placeholder">
      <h1>{title}</h1>
      <p>Placeholder page.</p>
    </section>
  );
}

export default function AppRoutes() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route path="/" element={<SearchPage />} />

        <Route element={<RequireSignedOut />}>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
        </Route>

        <Route element={<RequireAuth role="CUSTOMER" />}>
          <Route path="/checkout" element={<CheckoutPage />} />
          <Route path="/passengers" element={<PassengersPage />} />
          <Route path="/bookings" element={<BookingsPage admin={false} />} />
          <Route path="/bookings/:id" element={<BookingDetailPage admin={false} />} />
        </Route>

        <Route element={<RequireAuth role="ADMIN" />}>
          <Route path="/admin/crew" element={<CrewPage />} />
          <Route path="/admin/schedules" element={<SchedulesPage />} />
          <Route path="/admin/schedules/new" element={<ScheduleCreatePage />} />
          <Route path="/admin/schedules/:id" element={<ScheduleDetailPage />} />
          <Route path="/admin/bookings" element={<BookingsPage admin={true} />} />
          <Route
            path="/admin/bookings/:id"
            element={<BookingDetailPage admin={true} />}
          />
          <Route path="/admin/reports" element={<PlaceholderPage title="Reports" />} />
        </Route>

        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  );
}
