import { Link, Route, Routes } from 'react-router';
import { useAuth } from './auth/useAuth';
import { RequireAuth, RequireSignedOut } from './auth/guards';
import LoginPage from './auth/LoginPage';
import RegisterPage from './auth/RegisterPage';

function HomePage() {
  const { user, signOut } = useAuth();

  if (user) {
    return (
      <main className="placeholder">
        <h1>Flight Manager</h1>
        <p>
          Signed in as {user.email} ({user.role}).
        </p>
        <button className="button" type="button" onClick={signOut}>
          Sign out
        </button>
      </main>
    );
  }

  return (
    <main className="placeholder">
      <h1>Flight Manager</h1>
      <p>Frontend scaffold is ready.</p>
      <p>
        <Link to="/login">Sign in</Link> or <Link to="/register">create an account</Link>.
      </p>
    </main>
  );
}

function App() {
  return (
    <Routes>
      <Route path="/" element={<HomePage />} />

      <Route element={<RequireSignedOut />}>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
      </Route>

      <Route element={<RequireAuth />}>
        <Route
          path="/bookings"
          element={
            <main className="placeholder">
              <h1>Bookings</h1>
              <p>Placeholder page.</p>
            </main>
          }
        />
      </Route>
    </Routes>
  );
}

export default App;
