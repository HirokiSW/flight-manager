import { Link } from 'react-router';
import type { City } from '../../api/types';
import Empty from '../../components/Empty';
import { formatCityDateTime, formatDuration } from '../../utils/dates';
import { findCity, getCityName } from '../../utils/lookups';
import { formatMoney } from '../../utils/money';
import { getConnectionWarning } from './searchTrip';
import type { TripLeg } from './searchTrip';

interface TripPanelProps {
  trip: TripLeg[];
  cities: City[] | undefined;
  onRemoveLeg: (index: number) => void;
  onClearTrip: () => void;
}

function formatDeparture(instant: string, timezone: string | undefined): string {
  return timezone ? formatCityDateTime(instant, timezone) : instant;
}

export default function TripPanel({
  trip,
  cities,
  onRemoveLeg,
  onClearTrip,
}: TripPanelProps) {
  return (
    <aside className="panel trip-panel" aria-labelledby="trip-heading">
      <h2 id="trip-heading">Your trip</h2>

      {trip.length === 0 ? (
        <Empty message="No flights added yet. Add a flight from the results." />
      ) : (
        <>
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
                    <button
                      className="button button-secondary"
                      type="button"
                      onClick={() => onRemoveLeg(index)}
                    >
                      Remove
                    </button>
                  </div>
                  <p className="trip-route">
                    {getCityName(cities, leg.originCityId)} to{' '}
                    {getCityName(cities, leg.destinationCityId)}
                  </p>
                  <p>{leg.cabinClassName}</p>
                  <p>
                    Departs {formatDeparture(leg.departureAt, origin?.timezone)}
                    <br />
                    Arrives {formatDeparture(leg.arrivalAt, destination?.timezone)}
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

          <div className="trip-actions">
            <button className="button button-secondary" type="button" onClick={onClearTrip}>
              Clear trip
            </button>
            <Link className="button" to="/checkout">
              Continue to checkout
            </Link>
          </div>
        </>
      )}
    </aside>
  );
}
