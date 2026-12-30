import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { ApiRequestError } from '../../api/client';
import { createPassenger, updatePassenger } from '../../api/passengers';
import type { Gender, PassengerRequest, PassengerResponse } from '../../api/types';
import ErrorMessage from '../../components/ErrorMessage';
import Field from '../../components/Field';

interface PassengerFormProps {
  passenger: PassengerResponse | null;
  onStart: () => void;
  onSaved: (message: string) => void;
  onCancelEdit: () => void;
}

interface PassengerFormValues {
  firstName: string;
  lastName: string;
  middleInitial: string;
  birthDate: string;
  gender: Gender | '';
}

const genderLabels: Record<Gender, string> = {
  MALE: 'Male',
  FEMALE: 'Female',
  OTHER: 'Other',
  PREFER_NOT_TO_SAY: 'Prefer not to say',
};

function isPassengerField(name: string): name is keyof PassengerFormValues {
  return (
    name === 'firstName' ||
    name === 'lastName' ||
    name === 'middleInitial' ||
    name === 'birthDate' ||
    name === 'gender'
  );
}

export default function PassengerForm({
  passenger,
  onStart,
  onSaved,
  onCancelEdit,
}: PassengerFormProps) {
  const [serverError, setServerError] = useState<string | null>(null);
  const [serverDetails, setServerDetails] = useState<string[]>([]);

  const defaultValues: PassengerFormValues = {
    firstName: passenger?.firstName ?? '',
    lastName: passenger?.lastName ?? '',
    middleInitial: passenger?.middleInitial ?? '',
    birthDate: passenger?.birthDate ?? '',
    gender: passenger?.gender ?? '',
  };

  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<PassengerFormValues>({ defaultValues });

  async function onSubmit(values: PassengerFormValues) {
    onStart();
    setServerError(null);
    setServerDetails([]);

    // The form validation rejects an empty gender; this also narrows the type.
    if (!values.gender) {
      setError('gender', { message: 'Gender is required' });
      return;
    }

    const requestBody: PassengerRequest = {
      firstName: values.firstName,
      lastName: values.lastName,
      middleInitial: values.middleInitial,
      birthDate: values.birthDate,
      gender: values.gender,
    };

    try {
      if (passenger) {
        await updatePassenger(passenger.id, requestBody);
        onSaved('Passenger updated.');
      } else {
        await createPassenger(requestBody);
        reset(defaultValues);
        onSaved('Passenger added.');
      }
    } catch (error) {
      if (!(error instanceof ApiRequestError)) {
        setServerError('Something went wrong. Please try again.');
        return;
      }

      if (error.code === 'INVALID_REQUEST') {
        setError('birthDate', { message: error.message });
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
          if (isPassengerField(field)) {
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
      <div className="passenger-form-fields">
        <Field id="passenger-first-name" label="First name" error={errors.firstName?.message}>
          <input
            id="passenger-first-name"
            type="text"
            autoComplete="given-name"
            {...register('firstName', {
              required: 'First name is required',
              maxLength: { value: 100, message: 'First name must be at most 100 characters' },
            })}
          />
        </Field>

        <Field id="passenger-last-name" label="Last name" error={errors.lastName?.message}>
          <input
            id="passenger-last-name"
            type="text"
            autoComplete="family-name"
            {...register('lastName', {
              required: 'Last name is required',
              maxLength: { value: 100, message: 'Last name must be at most 100 characters' },
            })}
          />
        </Field>

        <Field
          id="passenger-middle-initial"
          label="Middle initial (optional)"
          hint="At most 10 characters."
          error={errors.middleInitial?.message}
        >
          <input
            id="passenger-middle-initial"
            type="text"
            {...register('middleInitial', {
              maxLength: {
                value: 10,
                message: 'Middle initial must be at most 10 characters',
              },
            })}
          />
        </Field>

        <Field id="passenger-birth-date" label="Birth date" error={errors.birthDate?.message}>
          <input
            id="passenger-birth-date"
            type="date"
            autoComplete="bday"
            {...register('birthDate', { required: 'Birth date is required' })}
          />
        </Field>

        <Field id="passenger-gender" label="Gender" error={errors.gender?.message}>
          <select
            id="passenger-gender"
            {...register('gender', { required: 'Gender is required' })}
          >
            <option value="">Select gender</option>
            {(Object.keys(genderLabels) as Gender[]).map((gender) => (
              <option key={gender} value={gender}>
                {genderLabels[gender]}
              </option>
            ))}
          </select>
        </Field>
      </div>

      <ErrorMessage message={serverError} details={serverDetails} />

      <div className="form-actions">
        <button className="button" type="submit" disabled={isSubmitting}>
          {passenger
            ? isSubmitting
              ? 'Saving...'
              : 'Save changes'
            : isSubmitting
              ? 'Adding...'
              : 'Add passenger'}
        </button>
        {passenger && (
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
