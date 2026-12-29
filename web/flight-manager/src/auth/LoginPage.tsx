import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useLocation, useNavigate } from 'react-router';
import { ApiRequestError } from '../api/client';
import type { LoginRequest } from '../api/types';
import { useAuth } from './useAuth';

interface LoginLocationState {
  from?: string;
  expired?: boolean;
  registered?: boolean;
}

export default function LoginPage() {
  const { signIn } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const state = location.state as LoginLocationState | null;
  const [serverError, setServerError] = useState<string | null>(null);
  const [serverDetails, setServerDetails] = useState<string[]>([]);

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<LoginRequest>({
    defaultValues: { email: '', password: '' },
  });

  async function onSubmit(values: LoginRequest) {
    setServerError(null);
    setServerDetails([]);

    try {
      await signIn(values);
      navigate(state?.from ?? '/', { replace: true });
    } catch (error) {
      if (error instanceof ApiRequestError) {
        setServerError(error.message);
        setServerDetails(error.details ?? []);
      } else {
        setServerError('Something went wrong. Please try again.');
      }
    }
  }

  return (
    <main className="auth-page">
      <h1>Sign in</h1>

      {state?.expired && (
        <p className="notice" role="status">
          Your session expired. Please sign in again.
        </p>
      )}
      {state?.registered && (
        <p className="notice" role="status">
          Account created. Please sign in.
        </p>
      )}

      <form onSubmit={handleSubmit(onSubmit)} noValidate>
        <div className="form-field">
          <label htmlFor="login-email">Email</label>
          <input
            id="login-email"
            type="email"
            autoComplete="email"
            {...register('email', { required: 'Email is required' })}
          />
          {errors.email && (
            <p className="error-message" role="alert">
              {errors.email.message}
            </p>
          )}
        </div>

        <div className="form-field">
          <label htmlFor="login-password">Password</label>
          <input
            id="login-password"
            type="password"
            autoComplete="current-password"
            {...register('password', { required: 'Password is required' })}
          />
          {errors.password && (
            <p className="error-message" role="alert">
              {errors.password.message}
            </p>
          )}
        </div>

        {serverError && (
          <div className="error-message" role="alert">
            <p>{serverError}</p>
            {serverDetails.length > 0 && (
              <ul>
                {serverDetails.map((detail) => (
                  <li key={detail}>{detail}</li>
                ))}
              </ul>
            )}
          </div>
        )}

        <button className="button" type="submit" disabled={isSubmitting}>
          {isSubmitting ? 'Signing in...' : 'Sign in'}
        </button>
      </form>

      <p className="auth-links">
        <Link to="/register">Create an account</Link>
      </p>
    </main>
  );
}
