import { useState } from 'react';
import type { FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router';
import { createBooking } from '../../api/bookings';
import { ApiRequestError, getErrorMessage } from '../../api/client';
import { getPassengersPage } from '../../api/passengers';
import type {
  AdditionalItem,
  BookingAddOnRequest,
  BookingRequest,
  PassengerResponse,
} from '../../api/types';
import Empty from '../../components/Empty';
import ErrorMessage from '../../components/ErrorMessage';
import Field from '../../components/Field';
import Loading from '../../components/Loading';
import { formatCityDateTime, formatDuration } from '../../utils/dates';
import {
  fetchAllPages,
  findCity,
  getCityName,
  useAdditionalItems,
  useCities,
} from '../../utils/lookups';
import { formatMoney } from '../../utils/money';
import { clearTrip, getConnectionWarning, loadTrip } from '../search/searchTrip';
import type { TripLeg } from '../search/searchTrip';

const TRIP_ERROR_CODES = [
  'INSUFFICIENT_CAPACITY',
  'FLIGHT_DEPARTED',
  'DUPLICATE_SCHEDULE',
  'CITY_CONTINUITY',
  'LAYOVER_TOO_SHORT',
];

function getPassengerName(passenger: PassengerResponse): string {
  const middle = passenger.middleInitial ? ` ${passenger.middleInitial}` : '';
  return `${passenger.firstName}${middle} ${passenger.lastName}`;
}

function getBookingErrorDetails(error: unknown): string[] {
  if (!(error instanceof ApiRequestError)) {
    return [];
  }

  const details = error.details ? [...error.details] : [];
  if (TRIP_ERROR_CODES.includes(error.code)) {
    details.push('Go back to search to adjust your trip and try again.');
  } else if (error.code === 'ADDON_INACTIVE') {
    details.push('Remove the unavailable add-on and try again.');
  }
  return details;
}

function getValidQuantity(raw: string): number | null {
  const quantity = Number(raw);
  if (raw.trim() === '' || !Number.isInteger(quantity) || quantity < 1 || quantity > 10) {
    return null;
  }
  return quantity;
}

function getEstimatedTotal(
  trip: TripLeg[],
  items: AdditionalItem[],
  selectedAddOns: Record<string, boolean>,
  quantities: Record<string, string>,
): number {
  let total = trip.reduce((sum, leg) => sum + leg.farePrice, 0);

  for (const item of items) {
    if (!selectedAddOns[item.id]) {
      continue;
    }
    const quantity = getValidQuantity(quantities[item.id] ?? '1');
    if (quantity !== null) {
      total += item.unitPrice * quantity;
    }
  }

  return total;
}

export default function CheckoutPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [trip] = useState<TripLeg[]>(loadTrip);
  const hasTrip = trip.length > 0;
  const [selectedPassengerId, setSelectedPassengerId] = useState('');
  const [passengerError, setPassengerError] = useState<string | null>(null);
  const [selectedAddOns, setSelectedAddOns] = useState<Record<string, boolean>>({});
  const [quantities, setQuantities] = useState<Record<string, string>>({});
  const [quantityErrors, setQuantityErrors] = useState<Record<string, string>>({});

  const citiesQuery = useCities();
  const passengersQuery = useQuery({
    queryKey: ['passengers', 'all'],
    queryFn: () => fetchAllPages(getPassengersPage),
    enabled: hasTrip,
  });
  const itemsQuery = useAdditionalItems(hasTrip);

  const bookingMutation = useMutation({
    mutationFn: createBooking,
    onSuccess: (booking) => {
      clearTrip();
      void queryClient.invalidateQueries({ queryKey: ['bookings'] });
      void queryClient.invalidateQueries({ queryKey: ['schedules'] });
      navigate(`/bookings/${booking.id}`, { replace: true });
    },
  });

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const passengers = passengersQuery.data;
    const items = itemsQuery.data;
    if (bookingMutation.isPending || !passengers || !items) {
      return;
    }

    let hasError = false;

    if (!selectedPassengerId) {
      setPassengerError('Select a passenger.');
      hasError = true;
    } else {
      setPassengerError(null);
    }

    const nextQuantityErrors: Record<string, string> = {};
    const addOns: BookingAddOnRequest[] = [];

    for (const item of items) {
      if (!selectedAddOns[item.id]) {
        continue;
      }
      const quantity = getValidQuantity(quantities[item.id] ?? '1');
      if (quantity === null) {
        nextQuantityErrors[item.id] = 'Enter a whole number from 1 to 10.';
        hasError = true;
      } else {
        addOns.push({ itemId: item.id, quantity });
      }
    }

    setQuantityErrors(nextQuantityErrors);

    if (hasError) {
      return;
    }

    const requestBody: BookingRequest = {
      passengerId: selectedPassengerId,
      legs: trip.map((leg) => leg.fareId),
      addOns,
    };
    bookingMutation.mutate(requestBody);
  }

  if (!hasTrip) {
    return (
      <section className="checkout-page">
        <h1>Checkout</h1>
        <div className="panel">
          <Empty message="Your trip is empty. Add a flight from the search page." />
          <Link className="button" to="/">
            Search flights
          </Link>
        </div>
      </section>
    );
  }

  const isLoading = citiesQuery.isPending || passengersQuery.isPending || itemsQuery.isPending;
  const loadError = citiesQuery.error ?? passengersQuery.error ?? itemsQuery.error;

  if (isLoading) {
    return (
      <section className="checkout-page">
        <h1>Checkout</h1>
        <Loading label="Loading checkout..." />
      </section>
    );
  }

  if (loadError || !citiesQuery.data || !passengersQuery.data || !itemsQuery.data) {
    return (
      <section className="checkout-page">
        <h1>Checkout</h1>
        <ErrorMessage message={getErrorMessage(loadError)} />
        <button
          className="button button-secondary"
          type="button"
          onClick={() => {
            if (citiesQuery.isError) {
              void citiesQuery.refetch();
            }
            if (passengersQuery.isError) {
              void passengersQuery.refetch();
            }
            if (itemsQuery.isError) {
              void itemsQuery.refetch();
            }
          }}
        >
          Try again
        </button>
      </section>
    );
  }

  const cities = citiesQuery.data;
  const passengers = passengersQuery.data;
  const items = itemsQuery.data;

  return (
    <section className="checkout-page">
      <h1>Checkout</h1>

      <div className="checkout-layout">
        <section className="panel" aria-labelledby="checkout-trip-heading">
          <h2 id="checkout-trip-heading">Your trip</h2>
          <ol className="trip-list">
            {trip.map((leg, index) => {
              const previousLeg = index > 0 ? trip[index - 1] : null;
              const warning = previousLeg ? getConnectionWarning(previousLeg, leg, cities) : null;
              const origin = findCity(cities, leg.originCityId);
              const destination = findCity(cities, leg.destinationCityId);

              return (
                <li className="trip-leg" key={leg.scheduleId}>
                  <div className="trip-leg-header">
                    <strong>{leg.flightNumber}</strong>
                  </div>
                  <p className="trip-route">
                    {getCityName(cities, leg.originCityId)} to{' '}
                    {getCityName(cities, leg.destinationCityId)}
                  </p>
                  <p>{leg.cabinClassName}</p>
                  <p>
                    Departs{' '}
                    {origin ? formatCityDateTime(leg.departureAt, origin.timezone) : leg.departureAt}
                    <br />
                    Arrives{' '}
                    {destination
                      ? formatCityDateTime(leg.arrivalAt, destination.timezone)
                      : leg.arrivalAt}
                  </p>
                  <p>
                    {formatDuration(leg.durationMinutes)} · {formatMoney(leg.farePrice)}
                  </p>
                  {warning && (
                    <p className="warning-message" role="status">
                      {warning}
                    </p>
                  )}
                </li>
              );
            })}
          </ol>
          <p>
            <Link to="/">Back to search</Link>
          </p>
        </section>

        <form className="panel" onSubmit={handleSubmit} noValidate>
          <h2>Booking details</h2>

          {passengers.length === 0 ? (
            <div className="checkout-no-passengers">
              <Empty message="You have no saved passengers yet." />
              <Link to="/passengers">Add a passenger</Link>
            </div>
          ) : (
            <>
              <Field id="checkout-passenger" label="Passenger" error={passengerError ?? undefined}>
                <select
                  id="checkout-passenger"
                  value={selectedPassengerId}
                  onChange={(event) => {
                    setSelectedPassengerId(event.target.value);
                    setPassengerError(null);
                  }}
                >
                  <option value="">Select a passenger</option>
                  {passengers.map((passenger) => (
                    <option key={passenger.id} value={passenger.id}>
                      {getPassengerName(passenger)} (born {passenger.birthDate})
                    </option>
                  ))}
                </select>
              </Field>
              <p className="checkout-link">
                <Link to="/passengers">Manage passengers</Link>
              </p>
            </>
          )}

          <h3>Add-ons</h3>
          {items.length === 0 ? (
            <Empty message="No add-ons available." />
          ) : (
            <>
              <p className="checkout-note">
                Add-ons apply once to this booking, not per flight. Select an add-on to set its
                quantity (1 to 10).
              </p>
              <ul className="addon-list">
                {items.map((item) => {
                  const isSelected = Boolean(selectedAddOns[item.id]);
                  const quantity = getValidQuantity(quantities[item.id] ?? '1');

                  return (
                    <li className="addon-row" key={item.id}>
                      <div className="addon-details">
                        <label className="addon-check" htmlFor={`addon-select-${item.id}`}>
                          <input
                            id={`addon-select-${item.id}`}
                            type="checkbox"
                            checked={isSelected}
                            onChange={(event) => {
                              const checked = event.target.checked;
                              setSelectedAddOns((previous) => ({
                                ...previous,
                                [item.id]: checked,
                              }));
                              if (checked) {
                                setQuantities((previous) => ({
                                  ...previous,
                                  [item.id]: previous[item.id] ?? '1',
                                }));
                              }
                              setQuantityErrors((previous) => {
                                if (!previous[item.id]) {
                                  return previous;
                                }
                                const next = { ...previous };
                                delete next[item.id];
                                return next;
                              });
                            }}
                          />
                          <span className="addon-name">{item.description}</span>
                        </label>
                        <p className="addon-price">{formatMoney(item.unitPrice)} each</p>
                        {isSelected && quantity !== null && (
                          <p className="addon-line-total">
                            Line total: {formatMoney(item.unitPrice * quantity)}
                          </p>
                        )}
                      </div>
                      <div className="addon-quantity">
                        <label htmlFor={`addon-quantity-${item.id}`}>Quantity</label>
                        <input
                          id={`addon-quantity-${item.id}`}
                          type="number"
                          min={1}
                          max={10}
                          step={1}
                          disabled={!isSelected}
                          aria-label={`Quantity for ${item.description}`}
                          value={quantities[item.id] ?? '1'}
                          onChange={(event) => {
                            const value = event.target.value;
                            setQuantities((previous) => ({ ...previous, [item.id]: value }));
                            setQuantityErrors((previous) => {
                              if (!previous[item.id]) {
                                return previous;
                              }
                              const next = { ...previous };
                              delete next[item.id];
                              return next;
                            });
                          }}
                        />
                        <ErrorMessage message={quantityErrors[item.id]} />
                      </div>
                    </li>
                  );
                })}
              </ul>
            </>
          )}

          <div className="checkout-summary">
            <p>Estimated total</p>
            <p className="checkout-total">
              {formatMoney(getEstimatedTotal(trip, items, selectedAddOns, quantities))}
            </p>
            <p className="checkout-note">
              The final total is confirmed by the server when you book.
            </p>
          </div>

          {bookingMutation.isError && (
            <ErrorMessage
              message={getErrorMessage(bookingMutation.error)}
              details={getBookingErrorDetails(bookingMutation.error)}
            />
          )}

          <button
            className="button"
            type="submit"
            disabled={bookingMutation.isPending || passengers.length === 0}
          >
            {bookingMutation.isPending ? 'Booking...' : 'Confirm booking'}
          </button>
        </form>
      </div>
    </section>
  );
}
