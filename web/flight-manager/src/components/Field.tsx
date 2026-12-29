import type { ReactNode } from 'react';
import ErrorMessage from './ErrorMessage';

interface FieldProps {
  id: string;
  label: string;
  error?: string;
  hint?: string;
  children: ReactNode;
}

export default function Field({ id, label, error, hint, children }: FieldProps) {
  return (
    <div className="form-field">
      <label htmlFor={id}>{label}</label>
      {children}
      {hint && <p>{hint}</p>}
      <ErrorMessage message={error} />
    </div>
  );
}
