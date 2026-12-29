import { Navigate, Outlet, useLocation } from 'react-router';
import type { Role } from '../api/types';
import Loading from '../components/Loading';
import NotAllowedPage from '../components/NotAllowedPage';
import { useAuth } from './useAuth';

export function RequireAuth({ role }: { role?: Role }) {
  const { user, isRestoring } = useAuth();
  const location = useLocation();

  if (isRestoring) {
    return <Loading label="Checking session..." />;
  }

  if (!user) {
    const from = location.pathname + location.search;
    return <Navigate to="/login" replace state={{ from }} />;
  }

  if (role && user.role !== role) {
    return <NotAllowedPage />;
  }

  return <Outlet />;
}

export function RequireSignedOut() {
  const { user, isRestoring } = useAuth();

  if (isRestoring) {
    return <Loading label="Checking session..." />;
  }

  if (user) {
    return <Navigate to="/" replace />;
  }

  return <Outlet />;
}
