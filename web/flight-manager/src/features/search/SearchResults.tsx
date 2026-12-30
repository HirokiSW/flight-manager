import type { City, ScheduleSearchItem, SearchFare } from '../../api/types';
import { getErrorMessage } from '../../api/client';
import { useAuth } from '../../auth/useAuth';
import Empty from '../../components/Empty';
import ErrorMessage from '../../components/ErrorMessage';
import Loading from '../../components/Loading';
import Pagination from '../../components/Pagination';
import { formatCityDateTime, formatDuration } from '../../utils/dates';
import { findCity, getCityName } from '../../utils/lookups';
import { formatMoney } from '../../utils/money';
import { isScheduleInTrip } from './searchTrip';
import type { TripLeg } from './searchTrip';

interface SearchResultsProps {
  data: {
    content: ScheduleSearchItem[];
    page: number;
    totalPages: number;
  } | null;
  cities: City[] | undefined;
  isLoading: boolean;
  error: unknown;
  hasSearched: boolean;
  trip: TripLeg[];
  onRetry: () => void;
  onPageChange: (page: number) => void;
  onAddLeg: (schedule: ScheduleSearchItem, fare: SearchFare) => void;
}

function formatDeparture(instant: string, timezone: string | undefined): string {
  return timezone ? formatCityDateTime(instant, timezone) : instant;
}

export default function SearchResults({
  data,
  cities,
  isLoading,
  error,
  hasSearched,
  trip,
  onRetry,
  onPageChange,
  onAddLeg,
}: SearchResultsProps) {
  const { user } = useAuth();
  const canAddToTrip = user?.role === 'CUSTOMER';

  if (!hasSearched) {
    return <Empty message="Choose an origin city and search to see flights." />;
  }

  if (isLoading) {
    return <Loading label="Searching flights..." />;
  }

  if (error) {
    return (
      <div>
        <ErrorMessage message={getErrorMessage(error)} />
        <button className="button button-secondary" type="button" onClick={onRetry}>
          Try again
        </button>
      </div>
    );
  }

  if (!data || data.content.length === 0) {
    return <Empty message="No flights found for this search." />;
  }

  return (
    <div>
      <div className="result-list">
        {data.content.map((schedule) => {
          const origin = findCity(cities, schedule.originCityId);
          const destination = findCity(cities, schedule.destinationCityId);
          const alreadyInTrip = isScheduleInTrip(trip, schedule.id);

          return (
            <article className="schedule-card" key={schedule.id}>
              <div className="schedule-header">
                <h3>{schedule.flightNumber}</h3>
                <p className="route">
                  {getCityName(cities, schedule.originCityId)} to{' '}
                  {getCityName(cities, schedule.destinationCityId)}
                </p>
              </div>

              <div className="schedule-times">
                <p>
                  Departs {formatDeparture(schedule.departureAt, origin?.timezone)}
                  <br />
                  Arrives {formatDeparture(schedule.arrivalAt, destination?.timezone)}
                </p>
                <p>Duration {formatDuration(schedule.durationMinutes)}</p>
              </div>

              {alreadyInTrip && (
                <p className="warning-message" role="status">
                  This flight is already in your trip.
                </p>
              )}

              <ul className="fare-list">
                {schedule.fares.map((fare) => {
                  const soldOut = fare.seatsLeft <= 0;
                  const buttonLabel = alreadyInTrip
                    ? 'In trip'
                    : soldOut
                      ? 'Sold out'
                      : 'Add to trip';

                  return (
                    <li
                      className={canAddToTrip ? 'fare-row' : 'fare-row fare-row-readonly'}
                      key={fare.id}
                    >
                      <span className="fare-name">{fare.cabinClassName}</span>
                      <span>{formatMoney(fare.farePrice)}</span>
                      <span className="fare-seats">
                        {soldOut ? 'Sold out' : `${fare.seatsLeft} seats left`}
                      </span>
                      {canAddToTrip && (
                        <button
                          className="button"
                          type="button"
                          disabled={soldOut || alreadyInTrip}
                          onClick={() => onAddLeg(schedule, fare)}
                        >
                          {buttonLabel}
                        </button>
                      )}
                    </li>
                  );
                })}
              </ul>
            </article>
          );
        })}
      </div>

      <Pagination
        page={data.page}
        totalPages={data.totalPages}
        onPageChange={onPageChange}
      />
    </div>
  );
}
