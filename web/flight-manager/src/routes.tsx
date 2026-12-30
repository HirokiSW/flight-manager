import { Route, Routes } from 'react-router';
import { RequireAuth, RequireSignedOut } from './auth/guards';
import LoginPage from './auth/LoginPage';
import RegisterPage from './auth/RegisterPage';
import Layout from './components/Layout';
import NotFoundPage from './components/NotFoundPage';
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
          <Route path="/bookings" element={<PlaceholderPage title="Bookings" />} />
          <Route path="/bookings/:id" element={<PlaceholderPage title="Booking details" />} />
        </Route>

        <Route element={<RequireAuth role="ADMIN" />}>
          <Route path="/admin/crew" element={<PlaceholderPage title="Crew" />} />
          <Route path="/admin/schedules" element={<PlaceholderPage title="Schedules" />} />
          <Route
            path="/admin/schedules/new"
            element={<PlaceholderPage title="New schedule" />}
          />
          <Route
            path="/admin/schedules/:id"
            element={<PlaceholderPage title="Schedule details" />}
          />
          <Route path="/admin/bookings" element={<PlaceholderPage title="Admin bookings" />} />
          <Route
            path="/admin/bookings/:id"
            element={<PlaceholderPage title="Admin booking details" />}
          />
          <Route path="/admin/reports" element={<PlaceholderPage title="Reports" />} />
        </Route>

        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  );
}
