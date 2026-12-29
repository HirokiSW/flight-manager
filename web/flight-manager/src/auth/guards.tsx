import { Navigate, Outlet, useLocation } from 'react-router';
import type { Role } from '../api/types';
import { useAuth } from './useAuth';

export function RequireAuth({ role }: { role?: Role }) {
  const { user, isRestoring } = useAuth();
  const location = useLocation();

  if (isRestoring) {
    return <p>Checking session...</p>;
  }

  if (!user) {
    const from = location.pathname + location.search;
    return <Navigate to="/login" replace state={{ from }} />;
  }

  if (role && user.role !== role) {
    return <p>Not allowed</p>;
  }

  return <Outlet />;
}

export function RequireSignedOut() {
  const { user, isRestoring } = useAuth();

  if (isRestoring) {
    return <p>Checking session...</p>;
  }

  if (user) {
    return <Navigate to="/" replace />;
  }

  return <Outlet />;
}
