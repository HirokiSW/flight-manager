import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { ApiRequestError } from '../../../api/client';
import { createCrew, updateCrew } from '../../../api/crew';
import type { CrewRequest, CrewResponse } from '../../../api/types';
import ErrorMessage from '../../../components/ErrorMessage';
import Field from '../../../components/Field';

interface CrewFormProps {
  crewMember: CrewResponse | null;
  onStart: () => void;
  onSaved: (message: string) => void;
  onCancelEdit: () => void;
}

interface CrewFormValues {
  firstName: string;
  lastName: string;
}

function isCrewField(name: string): name is keyof CrewFormValues {
  return name === 'firstName' || name === 'lastName';
}

export default function CrewForm({
  crewMember,
  onStart,
  onSaved,
  onCancelEdit,
}: CrewFormProps) {
  const [serverError, setServerError] = useState<string | null>(null);
  const [serverDetails, setServerDetails] = useState<string[]>([]);

  const defaultValues: CrewFormValues = {
    firstName: crewMember?.firstName ?? '',
    lastName: crewMember?.lastName ?? '',
  };

  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<CrewFormValues>({ defaultValues });

  async function onSubmit(values: CrewFormValues) {
    onStart();
    setServerError(null);
    setServerDetails([]);

    const requestBody: CrewRequest = {
      firstName: values.firstName,
      lastName: values.lastName,
    };

    try {
      if (crewMember) {
        await updateCrew(crewMember.id, requestBody);
        onSaved('Crew member updated.');
      } else {
        await createCrew(requestBody);
        reset(defaultValues);
        onSaved('Crew member added.');
      }
    } catch (error) {
      if (!(error instanceof ApiRequestError)) {
        setServerError('Something went wrong. Please try again.');
        return;
      }

      if (error.code === 'VALIDATION_FAILED' && error.details && error.details.length > 0) {
        const otherDetails: string[] = [];
        let hasFieldError = false;

        for (const detail of error.details) {
          const separator = detail.indexOf(':');
          if (separator === -1) {
            otherDetails.push(detail);
            continue;
          }

          const field = detail.slice(0, separator).trim();
          const message = detail.slice(separator + 1).trim();
          if (isCrewField(field)) {
            setError(field, { message });
            hasFieldError = true;
          } else {
            otherDetails.push(detail);
          }
        }

        if (hasFieldError && otherDetails.length === 0) {
          return;
        }
        setServerError(error.message);
        setServerDetails(otherDetails);
        return;
      }

      setServerError(error.message);
      setServerDetails(error.details ?? []);
    }
  }

  return (
    <form onSubmit={handleSubmit(onSubmit)} noValidate>
      <div className="crew-form-fields">
        <Field id="crew-first-name" label="First name" error={errors.firstName?.message}>
          <input
            id="crew-first-name"
            type="text"
            autoComplete="given-name"
            {...register('firstName', {
              required: 'First name is required',
              maxLength: { value: 100, message: 'First name must be at most 100 characters' },
            })}
          />
        </Field>

        <Field id="crew-last-name" label="Last name" error={errors.lastName?.message}>
          <input
            id="crew-last-name"
            type="text"
            autoComplete="family-name"
            {...register('lastName', {
              required: 'Last name is required',
              maxLength: { value: 100, message: 'Last name must be at most 100 characters' },
            })}
          />
        </Field>
      </div>

      <ErrorMessage message={serverError} details={serverDetails} />

      <div className="form-actions">
        <button className="button" type="submit" disabled={isSubmitting}>
          {crewMember
            ? isSubmitting
              ? 'Saving...'
              : 'Save changes'
            : isSubmitting
              ? 'Adding...'
              : 'Add crew member'}
        </button>
        {crewMember && (
          <button
            className="button button-secondary"
            type="button"
            onClick={onCancelEdit}
            disabled={isSubmitting}
          >
            Cancel edit
          </button>
        )}
      </div>
    </form>
  );
}
