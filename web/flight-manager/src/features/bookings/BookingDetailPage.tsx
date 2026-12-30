import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router';
import { cancelBooking, getBooking } from '../../api/bookings';
import { ApiRequestError, getErrorMessage } from '../../api/client';
import type { Booking, Gender } from '../../api/types';
import Empty from '../../components/Empty';
import ErrorMessage from '../../components/ErrorMessage';
import Loading from '../../components/Loading';
import { formatCityDateTime } from '../../utils/dates';
import { findCity, getCityName, useCities } from '../../utils/lookups';
import { formatMoney } from '../../utils/money';

const MANILA_TIME_ZONE = 'Asia/Manila';
const HOUR_MS = 60 * 60 * 1000;
const DAY_MS = 24 * HOUR_MS;

const genderLabels: Record<Gender, string> = {
  MALE: 'Male',
  FEMALE: 'Female',
  OTHER: 'Other',
  PREFER_NOT_TO_SAY: 'Prefer not to say',
};

interface BookingDetailPageProps {
  admin: boolean;
}

interface BookingDetailContentProps extends BookingDetailPageProps {
  bookingId: string;
}

function getPassengerName(booking: Booking): string {
  const { passenger } = booking;
  const middle = passenger.middleInitial ? ` ${passenger.middleInitial}` : '';
  return `${passenger.firstName}${middle} ${passenger.lastName}`;
}

function getStatusLabel(booking: Booking): string {
  return booking.status === 'CONFIRMED' ? 'Confirmed' : 'Cancelled';
}

function getRefundEstimate(booking: Booking, now: number): string {
  const departureTimes = booking.legs.map((leg) => Date.parse(leg.departureAt));
  if (departureTimes.length === 0 || departureTimes.some((time) => Number.isNaN(time))) {
    return 'Not available';
  }

  const bookedAt = Date.parse(booking.bookedAt);
  if (Number.isNaN(bookedAt)) {
    return 'Not available';
  }

  const earliestDeparture = Math.min(...departureTimes);
  if (earliestDeparture - now < HOUR_MS) {
    return 'None — the 24-hour cancellation window has closed.';
  }

  const graceEligible =
    earliestDeparture - bookedAt >= 7 * DAY_MS && now - bookedAt <= HOUR_MS;
  if (graceEligible) {
    return `Full refund (${formatMoney(booking.totalCost)})`;
  }

  const halfRefund = Math.ceil(Math.round(booking.totalCost * 100) / 200);
  return `50% refund (${formatMoney(halfRefund)})`;
}

export default function BookingDetailPage({ admin }: BookingDetailPageProps) {
  const { id } = useParams();
  const bookingId = id ?? '';
  return <BookingDetailContent key={bookingId} admin={admin} bookingId={bookingId} />;
}

function BookingDetailContent({ admin, bookingId }: BookingDetailContentProps) {
  const queryClient = useQueryClient();
  const [isConfirming, setIsConfirming] = useState(false);
  const [refundEstimate, setRefundEstimate] = useState('');
  const [notice, setNotice] = useState<string | null>(null);

  const bookingQuery = useQuery({
    queryKey: ['bookings', bookingId],
    queryFn: () => getBooking(bookingId),
    enabled: bookingId !== '',
  });
  const citiesQuery = useCities();

  const cancelMutation = useMutation({
    mutationFn: () => cancelBooking(bookingId),
    onSuccess: (updatedBooking) => {
      setIsConfirming(false);
      setNotice(
        `Booking cancelled. Refund: ${formatMoney(updatedBooking.refundAmount ?? 0)}.`,
      );
      queryClient.setQueryData(['bookings', bookingId], updatedBooking);
      void queryClient.invalidateQueries({ queryKey: ['bookings'] });
      void queryClient.invalidateQueries({ queryKey: ['schedules'] });
    },
    onError: (error) => {
      if (error instanceof ApiRequestError && error.code === 'BOOKING_ALREADY_CANCELLED') {
        setIsConfirming(false);
        void queryClient.invalidateQueries({ queryKey: ['bookings'] });
      }
    },
  });

  const listPath = admin ? '/admin/bookings' : '/bookings';
  const backLink = <Link to={listPath}>Back to bookings</Link>;

  if (bookingQuery.isPending || citiesQuery.isPending) {
    return (
      <section className="booking-detail-page">
        {backLink}
        <h1>Booking details</h1>
        <Loading label="Loading booking..." />
      </section>
    );
  }

  const loadError = bookingQuery.error ?? citiesQuery.error;
  if (loadError || !bookingQuery.data || !citiesQuery.data) {
    return (
      <section className="booking-detail-page">
        {backLink}
        <h1>Booking details</h1>
        <ErrorMessage message={getErrorMessage(loadError)} />
        <button
          className="button button-secondary"
          type="button"
          onClick={() => {
            if (bookingQuery.isError) {
              void bookingQuery.refetch();
            }
            if (citiesQuery.isError) {
              void citiesQuery.refetch();
            }
          }}
        >
          Try again
        </button>
      </section>
    );
  }

  const booking = bookingQuery.data;
  const cities = citiesQuery.data;

  return (
    <section className="booking-detail-page">
      {backLink}

      <div className="booking-page-header">
        <h1>Booking {booking.reference}</h1>
        <p className="booking-status">
          Status: <strong>{getStatusLabel(booking)}</strong>
        </p>
      </div>

      {notice && (
        <p className="notice" role="status">
          {notice}
        </p>
      )}

      {cancelMutation.isError && (
        <ErrorMessage message={getErrorMessage(cancelMutation.error)} />
      )}

      <section className="panel" aria-labelledby="booking-summary-heading">
        <h2 id="booking-summary-heading">Summary</h2>
        <dl className="booking-summary">
          <div>
            <dt>Passenger</dt>
            <dd>{getPassengerName(booking)}</dd>
          </div>
          <div>
            <dt>Birth date</dt>
            <dd>{booking.passenger.birthDate}</dd>
          </div>
          <div>
            <dt>Gender</dt>
            <dd>{genderLabels[booking.passenger.gender]}</dd>
          </div>
          <div>
            <dt>Booked at</dt>
            <dd>{formatCityDateTime(booking.bookedAt, MANILA_TIME_ZONE)}</dd>
          </div>
          {booking.cancelledAt && (
            <div>
              <dt>Cancelled at</dt>
              <dd>{formatCityDateTime(booking.cancelledAt, MANILA_TIME_ZONE)}</dd>
            </div>
          )}
          {booking.refundAmount !== null && (
            <div>
              <dt>Refund amount</dt>
              <dd>{formatMoney(booking.refundAmount)}</dd>
            </div>
          )}
          <div>
            <dt>Total cost</dt>
            <dd>{formatMoney(booking.totalCost)}</dd>
          </div>
        </dl>
      </section>

      <section className="panel" aria-labelledby="booking-flights-heading">
        <h2 id="booking-flights-heading">Flights</h2>
        <ol className="trip-list">
          {booking.legs.map((leg) => {
            const origin = findCity(cities, leg.originCityId);
            const destination = findCity(cities, leg.destinationCityId);

            return (
              <li className="trip-leg" key={leg.id}>
                <div className="trip-leg-header">
                  <strong>{leg.flightNumber}</strong>
                  <strong>{formatMoney(leg.segmentCost)}</strong>
                </div>
                <p className="trip-route">
                  {getCityName(cities, leg.originCityId)} to{' '}
                  {getCityName(cities, leg.destinationCityId)}
                </p>
                <p>{leg.cabinClassName}</p>
                <p>
                  Departs{' '}
                  {origin
                    ? formatCityDateTime(leg.departureAt, origin.timezone)
                    : leg.departureAt}
                  <br />
                  Arrives{' '}
                  {destination
                    ? formatCityDateTime(leg.arrivalAt, destination.timezone)
                    : leg.arrivalAt}
                </p>
              </li>
            );
          })}
        </ol>
      </section>

      <section className="panel" aria-labelledby="booking-addons-heading">
        <h2 id="booking-addons-heading">Add-ons</h2>
        {booking.addOns.length === 0 ? (
          <Empty message="No add-ons on this booking." />
        ) : (
          <div className="table-wrapper">
            <table>
              <thead>
                <tr>
                  <th scope="col">Description</th>
                  <th scope="col">Quantity</th>
                  <th scope="col">Unit price</th>
                  <th scope="col">Line total</th>
                </tr>
              </thead>
              <tbody>
                {booking.addOns.map((addOn) => (
                  <tr key={addOn.id}>
                    <td>{addOn.description}</td>
                    <td>{addOn.quantity}</td>
                    <td>{formatMoney(addOn.unitPriceAtBooking)}</td>
                    <td>{formatMoney(addOn.lineTotal)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {booking.status === 'CONFIRMED' && (
        <section className="panel" aria-labelledby="booking-cancel-heading">
          <h2 id="booking-cancel-heading">Cancel booking</h2>

          {!isConfirming ? (
            <>
              <p>You can cancel this booking before the cancellation deadline.</p>
              <button
                className="button"
                type="button"
                onClick={() => {
                  setNotice(null);
                  cancelMutation.reset();
                  setRefundEstimate(getRefundEstimate(booking, Date.now()));
                  setIsConfirming(true);
                }}
              >
                Cancel booking
              </button>
            </>
          ) : (
            <>
              <p>
                <strong>Cancel booking {booking.reference}?</strong>
              </p>
              <ul className="cancel-rules">
                <li>No cancellation under 24 hours before the first departure.</li>
                <li>
                  100% refund if cancelled within 24 hours of booking and at least 7 days before
                  the first departure.
                </li>
                <li>Otherwise, a 50% refund rounded up to the next whole peso.</li>
              </ul>
              <p>
                Estimated refund: <strong>{refundEstimate}</strong>
              </p>
              <div className="row-actions">
                <button
                  className="button"
                  type="button"
                  onClick={() => {
                    setRefundEstimate(getRefundEstimate(booking, Date.now()));
                    cancelMutation.mutate();
                  }}
                  disabled={cancelMutation.isPending}
                >
                  {cancelMutation.isPending ? 'Cancelling...' : 'Confirm cancellation'}
                </button>
                <button
                  className="button button-secondary"
                  type="button"
                  onClick={() => {
                    cancelMutation.reset();
                    setIsConfirming(false);
                  }}
                  disabled={cancelMutation.isPending}
                >
                  Keep booking
                </button>
              </div>
            </>
          )}
        </section>
      )}
    </section>
  );
}
