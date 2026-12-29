import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useNavigate } from 'react-router';
import { registerAccount } from '../api/auth';
import { ApiRequestError } from '../api/client';
import type { RegisterRequest } from '../api/types';

export default function RegisterPage() {
  const navigate = useNavigate();
  const [serverError, setServerError] = useState<string | null>(null);
  const [serverDetails, setServerDetails] = useState<string[]>([]);

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<RegisterRequest>({
    defaultValues: { email: '', password: '' },
  });

  async function onSubmit(values: RegisterRequest) {
    setServerError(null);
    setServerDetails([]);

    try {
      await registerAccount(values);
      navigate('/login', { replace: true, state: { registered: true } });
    } catch (error) {
      if (error instanceof ApiRequestError) {
        if (error.code === 'EMAIL_TAKEN') {
          setError('email', { message: error.message });
          return;
        }
        setServerError(error.message);
        setServerDetails(error.details ?? []);
      } else {
        setServerError('Something went wrong. Please try again.');
      }
    }
  }

  return (
    <main className="auth-page">
      <h1>Create an account</h1>

      <form onSubmit={handleSubmit(onSubmit)} noValidate>
        <div className="form-field">
          <label htmlFor="register-email">Email</label>
          <input
            id="register-email"
            type="email"
            autoComplete="email"
            {...register('email', {
              required: 'Email is required',
              pattern: {
                value: /^\S+@\S+\.\S+$/,
                message: 'Enter a valid email address',
              },
            })}
          />
          {errors.email && (
            <p className="error-message" role="alert">
              {errors.email.message}
            </p>
          )}
        </div>

        <div className="form-field">
          <label htmlFor="register-password">Password</label>
          <input
            id="register-password"
            type="password"
            autoComplete="new-password"
            {...register('password', {
              required: 'Password is required',
              minLength: { value: 8, message: 'Password must be at least 8 characters' },
              maxLength: { value: 72, message: 'Password must be at most 72 characters' },
            })}
          />
          <p>8 to 72 characters.</p>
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
          {isSubmitting ? 'Creating account...' : 'Create account'}
        </button>
      </form>

      <p className="auth-links">
        <Link to="/login">Already have an account? Sign in</Link>
      </p>
    </main>
  );
}
