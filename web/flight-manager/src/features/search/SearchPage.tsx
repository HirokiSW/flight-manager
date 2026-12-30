import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { useQuery } from '@tanstack/react-query';
import { getErrorMessage } from '../../api/client';
import { searchSchedules } from '../../api/search';
import type { ScheduleSearchItem, SearchFare } from '../../api/types';
import { useAuth } from '../../auth/useAuth';
import ErrorMessage from '../../components/ErrorMessage';
import Field from '../../components/Field';
import Loading from '../../components/Loading';
import { useCities } from '../../utils/lookups';
import SearchResults from './SearchResults';
import TripPanel from './TripPanel';
import { createTripLeg, isScheduleInTrip, loadTrip, saveTrip } from './searchTrip';
import type { TripLeg } from './searchTrip';

interface SearchFormValues {
  originCityId: string;
  destinationCityId: string;
  date: string;
}

interface SubmittedSearch extends SearchFormValues {
  page: number;
}

export default function SearchPage() {
  const { user } = useAuth();
  const isCustomer = user?.role === 'CUSTOMER';
  const [trip, setTrip] = useState<TripLeg[]>(loadTrip);
  const [form, setForm] = useState<SearchFormValues>({
    originCityId: '',
    destinationCityId: '',
    date: '',
  });
  const [originError, setOriginError] = useState<string | null>(null);
  const [submitted, setSubmitted] = useState<SubmittedSearch | null>(null);

  useEffect(() => {
    saveTrip(trip);
  }, [trip]);

  const citiesQuery = useCities();

  const searchQuery = useQuery({
    queryKey: ['schedules', 'search', submitted],
    queryFn: () => {
      if (!submitted) {
        throw new Error('No search submitted');
      }
      return searchSchedules({
        originCityId: submitted.originCityId,
        destinationCityId: submitted.destinationCityId,
        date: submitted.date,
        page: submitted.page,
      });
    },
    enabled: submitted !== null,
  });

  function updateFormField(field: keyof SearchFormValues, value: string) {
    setForm((previous) => ({ ...previous, [field]: value }));
    if (field === 'originCityId' && value) {
      setOriginError(null);
    }
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!form.originCityId) {
      setOriginError('Origin city is required.');
      return;
    }
    setOriginError(null);
    setSubmitted({ ...form, page: 0 });
  }

  function handleAddLeg(schedule: ScheduleSearchItem, fare: SearchFare) {
    if (!isCustomer) {
      return;
    }
    setTrip((currentTrip) => {
      if (isScheduleInTrip(currentTrip, schedule.id)) {
        return currentTrip;
      }
      return [...currentTrip, createTripLeg(schedule, fare)];
    });
  }

  function handleRemoveLeg(index: number) {
    setTrip((currentTrip) => currentTrip.filter((_, legIndex) => legIndex !== index));
  }

  function handleClearTrip() {
    setTrip([]);
  }

  function handlePageChange(page: number) {
    setSubmitted((previous) => (previous ? { ...previous, page } : previous));
  }

  return (
    <section className="search-page">
      <h1>Search flights</h1>

      {citiesQuery.isPending && <Loading label="Loading cities..." />}

      {citiesQuery.isError && (
        <div>
          <ErrorMessage message={getErrorMessage(citiesQuery.error)} />
          <button
            className="button button-secondary"
            type="button"
            onClick={() => void citiesQuery.refetch()}
          >
            Try again
          </button>
        </div>
      )}

      {citiesQuery.data && (
        <>
          <form className="panel search-form" onSubmit={handleSubmit} noValidate>
            <div className="search-form-fields">
              <Field id="search-origin" label="Origin city" error={originError ?? undefined}>
                <select
                  id="search-origin"
                  value={form.originCityId}
                  onChange={(event) => updateFormField('originCityId', event.target.value)}
                >
                  <option value="">Select origin city</option>
                  {citiesQuery.data.map((city) => (
                    <option key={city.id} value={city.id}>
                      {city.name}, {city.country}
                    </option>
                  ))}
                </select>
              </Field>

              <Field id="search-destination" label="Destination city (optional)">
                <select
                  id="search-destination"
                  value={form.destinationCityId}
                  onChange={(event) =>
                    updateFormField('destinationCityId', event.target.value)
                  }
                >
                  <option value="">Any destination</option>
                  {citiesQuery.data.map((city) => (
                    <option key={city.id} value={city.id}>
                      {city.name}, {city.country}
                    </option>
                  ))}
                </select>
              </Field>

              <Field
                id="search-date"
                label="Departure date (optional)"
                hint="Date in the origin city's time zone."
              >
                <input
                  id="search-date"
                  type="date"
                  value={form.date}
                  onChange={(event) => updateFormField('date', event.target.value)}
                />
              </Field>
            </div>

            <button className="button" type="submit">
              Search flights
            </button>
          </form>

          <div className="search-layout">
            <section className="search-results" aria-labelledby="results-heading">
              <h2 id="results-heading">Flights</h2>
              <SearchResults
                data={searchQuery.data ?? null}
                cities={citiesQuery.data}
                isLoading={submitted !== null && searchQuery.isPending}
                error={searchQuery.error}
                hasSearched={submitted !== null}
                trip={isCustomer ? trip : []}
                onRetry={() => void searchQuery.refetch()}
                onPageChange={handlePageChange}
                onAddLeg={handleAddLeg}
              />
            </section>

            {isCustomer ? (
              <TripPanel
                trip={trip}
                cities={citiesQuery.data}
                onRemoveLeg={handleRemoveLeg}
                onClearTrip={handleClearTrip}
              />
            ) : (
              <aside className="panel trip-panel" aria-labelledby="trip-heading">
                <h2 id="trip-heading">Your trip</h2>
                <p className="empty-state">
                  {user
                    ? 'Only customers can add flights to a trip.'
                    : 'Sign in as a customer to add flights to a trip.'}
                </p>
              </aside>
            )}
          </div>
        </>
      )}
    </section>
  );
}
