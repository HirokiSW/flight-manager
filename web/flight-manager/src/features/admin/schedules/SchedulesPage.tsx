import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { getErrorMessage } from '../../../api/client';
import { getSchedulesPage } from '../../../api/schedules';
import type { City, ScheduleResponse } from '../../../api/types';
import Empty from '../../../components/Empty';
import ErrorMessage from '../../../components/ErrorMessage';
import Loading from '../../../components/Loading';
import Pagination from '../../../components/Pagination';
import { formatCityDateTime } from '../../../utils/dates';
import { findCity, getCityName, useCities } from '../../../utils/lookups';

function getRoute(schedule: ScheduleResponse, cities: City[]): string {
  return `${getCityName(cities, schedule.originCityId)} to ${getCityName(
    cities,
    schedule.destinationCityId,
  )}`;
}

function getCityTime(instant: string, city: City | undefined): string {
  return city ? formatCityDateTime(instant, city.timezone) : instant;
}

function getFareSummary(schedule: ScheduleResponse): string {
  if (schedule.fares.length === 0) {
    return 'No fares';
  }
  return schedule.fares.map((fare) => fare.cabinClassName).join(', ');
}

export default function SchedulesPage() {
  const [page, setPage] = useState(0);

  const citiesQuery = useCities();
  const schedulesQuery = useQuery({
    queryKey: ['schedules', 'admin', page],
    queryFn: () => getSchedulesPage(page),
  });

  if (citiesQuery.isPending) {
    return (
      <section className="schedules-page">
        <h1>Schedules</h1>
        <Loading label="Loading schedules..." />
      </section>
    );
  }

  if (citiesQuery.isError || !citiesQuery.data) {
    return (
      <section className="schedules-page">
        <h1>Schedules</h1>
        <ErrorMessage message={getErrorMessage(citiesQuery.error)} />
        <button
          className="button button-secondary"
          type="button"
          onClick={() => void citiesQuery.refetch()}
        >
          Try again
        </button>
      </section>
    );
  }

  const cities = citiesQuery.data;

  return (
    <section className="schedules-page">
      <div className="schedule-page-header">
        <h1>Schedules</h1>
        <Link className="button" to="/admin/schedules/new">
          New schedule
        </Link>
      </div>

      <section className="panel" aria-labelledby="schedules-list-heading">
        <h2 id="schedules-list-heading">All schedules</h2>

        {schedulesQuery.isPending && <Loading label="Loading schedules..." />}

        {schedulesQuery.isError && (
          <div>
            <ErrorMessage message={getErrorMessage(schedulesQuery.error)} />
            <button
              className="button button-secondary"
              type="button"
              onClick={() => void schedulesQuery.refetch()}
            >
              Try again
            </button>
          </div>
        )}

        {schedulesQuery.data && schedulesQuery.data.content.length === 0 && (
          <Empty message="No schedules yet." />
        )}

        {schedulesQuery.data && schedulesQuery.data.content.length > 0 && (
          <>
            <div className="table-wrapper">
              <table>
                <thead>
                  <tr>
                    <th scope="col">Flight</th>
                    <th scope="col">Route</th>
                    <th scope="col">Departure</th>
                    <th scope="col">Arrival</th>
                    <th scope="col">Fares</th>
                    <th scope="col">Crew</th>
                    <th scope="col">Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {schedulesQuery.data.content.map((schedule) => (
                    <tr key={schedule.id}>
                      <td>{schedule.flightNumber}</td>
                      <td>{getRoute(schedule, cities)}</td>
                      <td>
                        {getCityTime(
                          schedule.departureAt,
                          findCity(cities, schedule.originCityId),
                        )}
                      </td>
                      <td>
                        {getCityTime(
                          schedule.arrivalAt,
                          findCity(cities, schedule.destinationCityId),
                        )}
                      </td>
                      <td>{getFareSummary(schedule)}</td>
                      <td>{schedule.crew.length} assigned</td>
                      <td>
                        <Link
                          className="button button-secondary"
                          to={`/admin/schedules/${schedule.id}`}
                        >
                          View
                        </Link>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <Pagination
              page={schedulesQuery.data.page}
              totalPages={schedulesQuery.data.totalPages}
              onPageChange={setPage}
            />
          </>
        )}
      </section>
    </section>
  );
}
