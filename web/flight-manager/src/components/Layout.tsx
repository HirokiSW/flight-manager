import { Link, NavLink, Outlet } from 'react-router';
import { useAuth } from '../auth/useAuth';
import SlowRequestNotice from './SlowRequestNotice';

function navClassName({ isActive }: { isActive: boolean }): string {
  return isActive ? 'nav-link nav-link-active' : 'nav-link';
}

export default function Layout() {
  const { user, isRestoring, signOut } = useAuth();

  return (
    <div className="app-shell">
      <header className="site-header">
        <div className="header-inner">
          <Link className="brand" to="/">
            Flight Manager
          </Link>

          <nav className="main-nav" aria-label="Main navigation">
            <NavLink className={navClassName} to="/" end>
              Search
            </NavLink>

            {!isRestoring && !user && (
              <>
                <NavLink className={navClassName} to="/login">
                  Sign in
                </NavLink>
                <NavLink className={navClassName} to="/register">
                  Register
                </NavLink>
              </>
            )}

            {!isRestoring && user?.role === 'CUSTOMER' && (
              <>
                <NavLink className={navClassName} to="/passengers">
                  Passengers
                </NavLink>
                <NavLink className={navClassName} to="/bookings">
                  Bookings
                </NavLink>
              </>
            )}

            {!isRestoring && user?.role === 'ADMIN' && (
              <>
                <NavLink className={navClassName} to="/admin/crew">
                  Crew
                </NavLink>
                <NavLink className={navClassName} to="/admin/schedules">
                  Schedules
                </NavLink>
                <NavLink className={navClassName} to="/admin/bookings">
                  Bookings
                </NavLink>
                <NavLink className={navClassName} to="/admin/reports">
                  Reports
                </NavLink>
              </>
            )}
          </nav>

          {!isRestoring && user && (
            <div className="account-area">
              <span className="account-email">{user.email}</span>
              <button className="button button-secondary" type="button" onClick={signOut}>
                Sign out
              </button>
            </div>
          )}
        </div>
      </header>

      <main className="page-container">
        <SlowRequestNotice />
        <Outlet />
      </main>
    </div>
  );
}
