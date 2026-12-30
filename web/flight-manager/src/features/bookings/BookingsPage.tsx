import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { getBookingsPage } from '../../api/bookings';
import { getErrorMessage } from '../../api/client';
import { getPassengersPage } from '../../api/passengers';
import type { Booking, BookingStatus, City } from '../../api/types';
import Empty from '../../components/Empty';
import ErrorMessage from '../../components/ErrorMessage';
import Field from '../../components/Field';
import Loading from '../../components/Loading';
import Pagination from '../../components/Pagination';
import { formatCityDateTime } from '../../utils/dates';
import { fetchAllPages, findCity, getCityName, useCities } from '../../utils/lookups';
import { formatMoney } from '../../utils/money';

const MANILA_TIME_ZONE = 'Asia/Manila';

interface BookingsPageProps {
  admin: boolean;
}

function getPassengerName(passenger: {
  firstName: string;
  middleInitial: string | null;
  lastName: string;
}): string {
  const middle = passenger.middleInitial ? ` ${passenger.middleInitial}` : '';
  return `${passenger.firstName}${middle} ${passenger.lastName}`;
}

function getRoute(booking: Booking, cities: City[]): string {
  const firstLeg = booking.legs[0];
  const lastLeg = booking.legs[booking.legs.length - 1];
  if (!firstLeg || !lastLeg) {
    return 'No flights';
  }
  return `${getCityName(cities, firstLeg.originCityId)} to ${getCityName(
    cities,
    lastLeg.destinationCityId,
  )}`;
}

function getFirstDeparture(booking: Booking, cities: City[]): string {
  const firstLeg = booking.legs[0];
  if (!firstLeg) {
    return '—';
  }
  const origin = findCity(cities, firstLeg.originCityId);
  return origin
    ? formatCityDateTime(firstLeg.departureAt, origin.timezone)
    : firstLeg.departureAt;
}

function getStatusLabel(status: BookingStatus): string {
  return status === 'CONFIRMED' ? 'Confirmed' : 'Cancelled';
}

export default function BookingsPage({ admin }: BookingsPageProps) {
  const [page, setPage] = useState(0);
  const [passengerId, setPassengerId] = useState('');
  const [status, setStatus] = useState<BookingStatus | ''>('');
  const [date, setDate] = useState('');

  const citiesQuery = useCities();
  const passengersQuery = useQuery({
    queryKey: ['passengers', 'all'],
    queryFn: () => fetchAllPages(getPassengersPage),
  });
  const bookingsQuery = useQuery({
    queryKey: ['bookings', 'list', { page, passengerId, status, date }],
    queryFn: () =>
      getBookingsPage({
        page,
        passengerId: passengerId || undefined,
        status: status || undefined,
        date: date || undefined,
      }),
  });

  const heading = admin ? 'All bookings' : 'Bookings';
  const basePath = admin ? '/admin/bookings' : '/bookings';
  const lookupsLoading = citiesQuery.isPending || passengersQuery.isPending;
  const lookupsError = citiesQuery.error ?? passengersQuery.error;
  const hasFilters = Boolean(passengerId || status || date);

  function clearFilters() {
    setPassengerId('');
    setStatus('');
    setDate('');
    setPage(0);
  }

  if (lookupsLoading) {
    return (
      <section className="bookings-page">
        <h1>{heading}</h1>
        <Loading label="Loading bookings..." />
      </section>
    );
  }

  if (lookupsError || !citiesQuery.data || !passengersQuery.data) {
    return (
      <section className="bookings-page">
        <h1>{heading}</h1>
        <ErrorMessage message={getErrorMessage(lookupsError)} />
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
          }}
        >
          Try again
        </button>
      </section>
    );
  }

  const cities = citiesQuery.data;
  const passengers = passengersQuery.data;

  return (
    <section className="bookings-page">
      <h1>{heading}</h1>

      <section className="panel" aria-labelledby="booking-filters-heading">
        <h2 id="booking-filters-heading">Filters</h2>
        <div className="booking-filters">
          <Field id="booking-filter-passenger" label="Passenger">
            <select
              id="booking-filter-passenger"
              value={passengerId}
              onChange={(event) => {
                setPassengerId(event.target.value);
                setPage(0);
              }}
            >
              <option value="">All passengers</option>
              {passengers.map((passenger) => (
                <option key={passenger.id} value={passenger.id}>
                  {getPassengerName(passenger)}
                </option>
              ))}
            </select>
          </Field>

          <Field id="booking-filter-status" label="Status">
            <select
              id="booking-filter-status"
              value={status}
              onChange={(event) => {
                setStatus(event.target.value as BookingStatus | '');
                setPage(0);
              }}
            >
              <option value="">All statuses</option>
              <option value="CONFIRMED">Confirmed</option>
              <option value="CANCELLED">Cancelled</option>
            </select>
          </Field>

          <Field id="booking-filter-date" label="Booking date (Asia/Manila)">
            <input
              id="booking-filter-date"
              type="date"
              value={date}
              onChange={(event) => {
                setDate(event.target.value);
                setPage(0);
              }}
            />
          </Field>
        </div>
        <div className="booking-filter-actions">
          <button
            className="button button-secondary"
            type="button"
            onClick={clearFilters}
            disabled={!hasFilters}
          >
            Clear filters
          </button>
        </div>
      </section>

      <section className="panel" aria-labelledby="bookings-list-heading">
        <h2 id="bookings-list-heading">Bookings</h2>

        {bookingsQuery.isPending && <Loading label="Loading bookings..." />}

        {bookingsQuery.isError && (
          <div>
            <ErrorMessage message={getErrorMessage(bookingsQuery.error)} />
            <button
              className="button button-secondary"
              type="button"
              onClick={() => void bookingsQuery.refetch()}
            >
              Try again
            </button>
          </div>
        )}

        {bookingsQuery.data && bookingsQuery.data.content.length === 0 && (
          <Empty
            message={
              hasFilters ? 'No bookings match these filters.' : 'No bookings yet.'
            }
          />
        )}

        {bookingsQuery.data && bookingsQuery.data.content.length > 0 && (
          <>
            <div className="table-wrapper">
              <table>
                <thead>
                  <tr>
                    <th scope="col">Reference</th>
                    <th scope="col">Passenger</th>
                    <th scope="col">Route</th>
                    <th scope="col">First departure</th>
                    <th scope="col">Booked at</th>
                    <th scope="col">Status</th>
                    <th scope="col">Total</th>
                    <th scope="col">Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {bookingsQuery.data.content.map((booking) => (
                    <tr key={booking.id}>
                      <td>
                        <Link to={`${basePath}/${booking.id}`}>{booking.reference}</Link>
                      </td>
                      <td>{getPassengerName(booking.passenger)}</td>
                      <td>{getRoute(booking, cities)}</td>
                      <td>{getFirstDeparture(booking, cities)}</td>
                      <td>{formatCityDateTime(booking.bookedAt, MANILA_TIME_ZONE)}</td>
                      <td>{getStatusLabel(booking.status)}</td>
                      <td>{formatMoney(booking.totalCost)}</td>
                      <td>
                        <Link className="button button-secondary" to={`${basePath}/${booking.id}`}>
                          View
                        </Link>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <Pagination
              page={bookingsQuery.data.page}
              totalPages={bookingsQuery.data.totalPages}
              onPageChange={setPage}
            />
          </>
        )}
      </section>
    </section>
  );
}
