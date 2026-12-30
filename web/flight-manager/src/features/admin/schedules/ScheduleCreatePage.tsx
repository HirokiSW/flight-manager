import { useEffect, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useFieldArray, useForm, useWatch } from 'react-hook-form';
import { Link, useNavigate } from 'react-router';
import { ApiRequestError, getErrorMessage } from '../../../api/client';
import { getCrewPage } from '../../../api/crew';
import { createSchedule } from '../../../api/schedules';
import type {
  AssignmentRequest,
  CrewRole,
  FareRequest,
  ScheduleRequest,
} from '../../../api/types';
import Empty from '../../../components/Empty';
import ErrorMessage from '../../../components/ErrorMessage';
import Field from '../../../components/Field';
import Loading from '../../../components/Loading';
import { addMinutesToInstant, cityLocalDateTimeToIso, formatCityDateTime } from '../../../utils/dates';
import {
  fetchAllPages,
  findCity,
  findFlight,
  getCityName,
  useCabinClasses,
  useCities,
  useFlights,
} from '../../../utils/lookups';

const crewRoleLabels: Record<CrewRole, string> = {
  PILOT: 'Pilot',
  FIRST_OFFICER: 'First officer',
  FLIGHT_ATTENDANT: 'Flight attendant',
};

interface FareRowValues {
  cabinClassId: string;
  farePrice: string;
  seatCapacity: string;
}

interface CrewRowValues {
  crewMemberId: string;
  role: CrewRole | '';
}

interface ScheduleFormValues {
  flightId: string;
  departureAt: string;
  durationHours: string;
  durationMinutes: string;
  fares: FareRowValues[];
  crew: CrewRowValues[];
}

const defaultValues: ScheduleFormValues = {
  flightId: '',
  departureAt: '',
  durationHours: '',
  durationMinutes: '',
  fares: [{ cabinClassId: '', farePrice: '', seatCapacity: '' }],
  crew: [{ crewMemberId: '', role: '' }],
};

const FARE_PRICE_PATTERN = /^\d{1,8}(\.\d{1,2})?$/;
const SEAT_CAPACITY_PATTERN = /^\d+$/;
const DURATION_PATTERN = /^\d+$/;
const MAX_SEAT_CAPACITY = 2147483647;

function validateFarePrice(value: string): string | true {
  if (!FARE_PRICE_PATTERN.test(value.trim())) {
    return 'Enter a fare from 0.00 to 99999999.99 with at most 2 decimals';
  }
  return true;
}

function validateSeatCapacity(value: string): string | true {
  const trimmed = value.trim();
  if (!SEAT_CAPACITY_PATTERN.test(trimmed)) {
    return 'Enter a whole number from 1 to 2147483647';
  }
  const capacity = Number(trimmed);
  if (!Number.isInteger(capacity) || capacity < 1 || capacity > MAX_SEAT_CAPACITY) {
    return 'Enter a whole number from 1 to 2147483647';
  }
  return true;
}

function validateDurationHours(value: string): string | true {
  const trimmed = value.trim();
  if (!DURATION_PATTERN.test(trimmed) || !Number.isSafeInteger(Number(trimmed))) {
    return 'Enter whole hours of 0 or more';
  }
  return true;
}

function validateDurationMinutes(value: string): string | true {
  const trimmed = value.trim();
  if (!DURATION_PATTERN.test(trimmed) || Number(trimmed) > 59) {
    return 'Enter whole minutes from 0 to 59';
  }
  return true;
}

function getDurationMinutes(hours: string, minutes: string): number | null {
  const hoursText = hours.trim();
  const minutesText = minutes.trim();
  if (!DURATION_PATTERN.test(hoursText) || !DURATION_PATTERN.test(minutesText)) {
    return null;
  }
  const total = Number(hoursText) * 60 + Number(minutesText);
  if (!Number.isSafeInteger(total) || total < 1 || Number(minutesText) > 59) {
    return null;
  }
  return total;
}

export default function ScheduleCreatePage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [serverError, setServerError] = useState<string | null>(null);
  const [serverDetails, setServerDetails] = useState<string[]>([]);

  const citiesQuery = useCities();
  const flightsQuery = useFlights();
  const cabinClassesQuery = useCabinClasses();
  const crewQuery = useQuery({
    queryKey: ['crew', 'all'],
    queryFn: () => fetchAllPages(getCrewPage),
  });

  const {
    register,
    control,
    handleSubmit,
    setError,
    setValue,
    clearErrors,
    formState: { errors, isSubmitting },
  } = useForm<ScheduleFormValues>({ defaultValues });

  const fareFields = useFieldArray({ control, name: 'fares' });
  const crewFields = useFieldArray({ control, name: 'crew' });
  const watchedFlightId = useWatch({ control, name: 'flightId' });
  const watchedDepartureAt = useWatch({ control, name: 'departureAt' });
  const watchedDurationHours = useWatch({ control, name: 'durationHours' });
  const watchedDurationMinutes = useWatch({ control, name: 'durationMinutes' });

  useEffect(() => {
    setValue('departureAt', '');
    clearErrors(['departureAt']);
  }, [watchedFlightId, setValue, clearErrors]);

  const cities = citiesQuery.data;
  const flights = flightsQuery.data;
  const cabinClasses = cabinClassesQuery.data;
  const crewMembers = crewQuery.data;

  if (
    citiesQuery.isPending ||
    flightsQuery.isPending ||
    cabinClassesQuery.isPending ||
    crewQuery.isPending
  ) {
    return (
      <section className="schedule-create-page">
        <h1>New schedule</h1>
        <Loading label="Loading schedule form..." />
      </section>
    );
  }

  const loadError =
    citiesQuery.error ?? flightsQuery.error ?? cabinClassesQuery.error ?? crewQuery.error;

  if (loadError || !cities || !flights || !cabinClasses || !crewMembers) {
    return (
      <section className="schedule-create-page">
        <h1>New schedule</h1>
        <ErrorMessage message={getErrorMessage(loadError)} />
        <button
          className="button button-secondary"
          type="button"
          onClick={() => {
            if (citiesQuery.isError) {
              void citiesQuery.refetch();
            }
            if (flightsQuery.isError) {
              void flightsQuery.refetch();
            }
            if (cabinClassesQuery.isError) {
              void cabinClassesQuery.refetch();
            }
            if (crewQuery.isError) {
              void crewQuery.refetch();
            }
          }}
        >
          Try again
        </button>
      </section>
    );
  }

  if (crewMembers.length === 0) {
    return (
      <section className="schedule-create-page">
        <h1>New schedule</h1>
        <div className="panel">
          <Empty message="No crew members available. Add crew members before creating a schedule." />
          <Link className="button" to="/admin/crew">
            Manage crew
          </Link>
        </div>
      </section>
    );
  }

  const selectedFlight = findFlight(flights, watchedFlightId);
  const originCity = selectedFlight ? findCity(cities, selectedFlight.originCityId) : undefined;
  const destinationCity = selectedFlight
    ? findCity(cities, selectedFlight.destinationCityId)
    : undefined;

  const previewDeparture = originCity
    ? cityLocalDateTimeToIso(watchedDepartureAt, originCity.timezone)
    : null;
  const previewDuration = getDurationMinutes(watchedDurationHours, watchedDurationMinutes);
  const previewArrival =
    previewDeparture && previewDuration !== null
      ? addMinutesToInstant(previewDeparture, previewDuration)
      : null;

  async function onSubmit(values: ScheduleFormValues) {
    setServerError(null);
    setServerDetails([]);

    const flight = findFlight(flights, values.flightId);
    const origin = flight ? findCity(cities, flight.originCityId) : undefined;
    const destination = flight ? findCity(cities, flight.destinationCityId) : undefined;
    if (!flight || !origin || !destination) {
      setError('flightId', { message: 'Select a valid flight' });
      return;
    }

    const departureAt = cityLocalDateTimeToIso(values.departureAt, origin.timezone);
    if (!departureAt) {
      setError('departureAt', {
        message: `Enter a valid date and time in ${origin.name} time`,
      });
      return;
    }

    const durationMinutes = getDurationMinutes(
      values.durationHours,
      values.durationMinutes,
    );
    if (durationMinutes === null) {
      setError('durationMinutes', { message: 'Enter a duration of at least 1 minute' });
      return;
    }

    const arrivalAt = addMinutesToInstant(departureAt, durationMinutes);
    if (!arrivalAt) {
      setError('durationMinutes', {
        message: 'Duration results in an invalid arrival time',
      });
      return;
    }

    const fares: FareRequest[] = values.fares.map((fare) => ({
      cabinClassId: fare.cabinClassId,
      farePrice: Number(fare.farePrice),
      seatCapacity: Number(fare.seatCapacity),
    }));

    const crew: AssignmentRequest[] = [];
    for (const assignment of values.crew) {
      if (!assignment.role) {
        setServerError('Select a role for each crew assignment.');
        return;
      }
      crew.push({ crewMemberId: assignment.crewMemberId, role: assignment.role });
    }

    const requestBody: ScheduleRequest = {
      flightId: values.flightId,
      departureAt,
      arrivalAt,
      fares,
      crew,
    };

    try {
      const schedule = await createSchedule(requestBody);
      void queryClient.invalidateQueries({ queryKey: ['schedules'] });
      navigate(`/admin/schedules/${schedule.id}`);
    } catch (error) {
      if (!(error instanceof ApiRequestError)) {
        setServerError('Something went wrong. Please try again.');
        return;
      }
      setServerError(error.message);
      setServerDetails(error.details ?? []);
    }
  }

  return (
    <section className="schedule-create-page">
      <h1>New schedule</h1>

      <form className="panel" onSubmit={handleSubmit(onSubmit)} noValidate>
        <h2>Flight and times</h2>

        <Field id="schedule-flight" label="Flight" error={errors.flightId?.message}>
          <select
            id="schedule-flight"
            {...register('flightId', { required: 'Flight is required' })}
          >
            <option value="">Select flight</option>
            {flights.map((flight) => (
              <option key={flight.id} value={flight.id}>
                {flight.flightNumber}: {getCityName(cities, flight.originCityId)} to{' '}
                {getCityName(cities, flight.destinationCityId)}
              </option>
            ))}
          </select>
        </Field>

        <div className="schedule-time-fields">
          <Field
            id="schedule-departure"
            label={
              originCity
                ? `Departure time (${originCity.name} time)`
                : 'Departure time (select a flight first)'
            }
            hint={
              originCity
                ? `Entered in ${originCity.name} time (${originCity.timezone}).`
                : undefined
            }
            error={errors.departureAt?.message}
          >
            <input
              id="schedule-departure"
              type="datetime-local"
              {...register('departureAt', { required: 'Departure time is required' })}
            />
          </Field>

          <Field
            id="schedule-duration-hours"
            label="Duration (hours)"
            error={errors.durationHours?.message}
          >
            <input
              id="schedule-duration-hours"
              type="number"
              min={0}
              step={1}
              {...register('durationHours', {
                required: 'Hours are required',
                validate: validateDurationHours,
              })}
            />
          </Field>

          <Field
            id="schedule-duration-minutes"
            label="Duration (minutes)"
            error={errors.durationMinutes?.message}
          >
            <input
              id="schedule-duration-minutes"
              type="number"
              min={0}
              max={59}
              step={1}
              {...register('durationMinutes', {
                required: 'Minutes are required',
                validate: validateDurationMinutes,
              })}
            />
          </Field>
        </div>

        <p className="schedule-arrival-preview">
          <strong>
            Arrival ({destinationCity ? `${destinationCity.name} time` : 'destination time'}):
          </strong>{' '}
          {previewArrival && destinationCity
            ? formatCityDateTime(previewArrival, destinationCity.timezone)
            : 'Enter a departure time and duration to see the computed arrival time.'}
        </p>

        <p className="schedule-note">
          Departure is entered in the origin city's time zone, not the browser's. Arrival is
          computed from departure plus duration and shown in the destination city's time zone.
        </p>

        <fieldset className="schedule-fieldset">
          <legend>Fares</legend>
          <div className="schedule-rows">
            {fareFields.fields.map((field, index) => (
              <div className="schedule-row schedule-fare-row" key={field.id}>
                <Field
                  id={`fare-cabin-${field.id}`}
                  label="Cabin class"
                  error={errors.fares?.[index]?.cabinClassId?.message}
                >
                  <select
                    id={`fare-cabin-${field.id}`}
                    {...register(`fares.${index}.cabinClassId`, {
                      required: 'Cabin class is required',
                    })}
                  >
                    <option value="">Select cabin class</option>
                    {cabinClasses.map((cabinClass) => (
                      <option key={cabinClass.id} value={cabinClass.id}>
                        {cabinClass.name}
                      </option>
                    ))}
                  </select>
                </Field>

                <Field
                  id={`fare-price-${field.id}`}
                  label="Fare price (PHP)"
                  error={errors.fares?.[index]?.farePrice?.message}
                >
                  <input
                    id={`fare-price-${field.id}`}
                    type="number"
                    min={0}
                    max={99999999.99}
                    step={0.01}
                    {...register(`fares.${index}.farePrice`, {
                      required: 'Fare price is required',
                      validate: validateFarePrice,
                    })}
                  />
                </Field>

                <Field
                  id={`fare-capacity-${field.id}`}
                  label="Seat capacity"
                  error={errors.fares?.[index]?.seatCapacity?.message}
                >
                  <input
                    id={`fare-capacity-${field.id}`}
                    type="number"
                    min={1}
                    max={MAX_SEAT_CAPACITY}
                    step={1}
                    {...register(`fares.${index}.seatCapacity`, {
                      required: 'Seat capacity is required',
                      validate: validateSeatCapacity,
                    })}
                  />
                </Field>

                <button
                  className="button button-secondary"
                  type="button"
                  onClick={() => fareFields.remove(index)}
                  disabled={fareFields.fields.length === 1}
                  aria-label={`Remove fare ${index + 1}`}
                >
                  Remove fare
                </button>
              </div>
            ))}
          </div>
          <button
            className="button button-secondary"
            type="button"
            onClick={() =>
              fareFields.append({ cabinClassId: '', farePrice: '', seatCapacity: '' })
            }
          >
            Add fare
          </button>
        </fieldset>

        <fieldset className="schedule-fieldset">
          <legend>Crew assignments</legend>
          <div className="schedule-rows">
            {crewFields.fields.map((field, index) => (
              <div className="schedule-row schedule-crew-row" key={field.id}>
                <Field
                  id={`crew-member-${field.id}`}
                  label="Crew member"
                  error={errors.crew?.[index]?.crewMemberId?.message}
                >
                  <select
                    id={`crew-member-${field.id}`}
                    {...register(`crew.${index}.crewMemberId`, {
                      required: 'Crew member is required',
                    })}
                  >
                    <option value="">Select crew member</option>
                    {crewMembers.map((crewMember) => (
                      <option key={crewMember.id} value={crewMember.id}>
                        {crewMember.firstName} {crewMember.lastName}
                      </option>
                    ))}
                  </select>
                </Field>

                <Field
                  id={`crew-role-${field.id}`}
                  label="Role"
                  error={errors.crew?.[index]?.role?.message}
                >
                  <select
                    id={`crew-role-${field.id}`}
                    {...register(`crew.${index}.role`, { required: 'Role is required' })}
                  >
                    <option value="">Select role</option>
                    {(Object.keys(crewRoleLabels) as CrewRole[]).map((role) => (
                      <option key={role} value={role}>
                        {crewRoleLabels[role]}
                      </option>
                    ))}
                  </select>
                </Field>

                <button
                  className="button button-secondary"
                  type="button"
                  onClick={() => crewFields.remove(index)}
                  disabled={crewFields.fields.length === 1}
                  aria-label={`Remove crew assignment ${index + 1}`}
                >
                  Remove crew
                </button>
              </div>
            ))}
          </div>
          <button
            className="button button-secondary"
            type="button"
            onClick={() => crewFields.append({ crewMemberId: '', role: '' })}
          >
            Add crew assignment
          </button>
        </fieldset>

        <ErrorMessage message={serverError} details={serverDetails} />

        <div className="form-actions">
          <button className="button" type="submit" disabled={isSubmitting}>
            {isSubmitting ? 'Creating...' : 'Create schedule'}
          </button>
          <Link className="button button-secondary" to="/admin/schedules">
            Cancel
          </Link>
        </div>
      </form>
    </section>
  );
}
