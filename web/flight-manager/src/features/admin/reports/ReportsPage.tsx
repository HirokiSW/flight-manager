import { useState } from 'react';
import type { FormEvent } from 'react';
import { useQuery } from '@tanstack/react-query';
import { getErrorMessage } from '../../../api/client';
import { getCrewAssignmentsReport, getSalesReport } from '../../../api/reports';
import type { City, CrewRole, ReportPeriod } from '../../../api/types';
import Empty from '../../../components/Empty';
import ErrorMessage from '../../../components/ErrorMessage';
import Field from '../../../components/Field';
import Loading from '../../../components/Loading';
import { formatCityDateTime, formatDateOnly, getDateInTimeZone } from '../../../utils/dates';
import { findCity, getCityName, useCities } from '../../../utils/lookups';
import { formatMoney } from '../../../utils/money';

const MANILA_TIME_ZONE = 'Asia/Manila';

const periods: ReportPeriod[] = ['DAY', 'WEEK', 'MONTH', 'YEAR'];

const periodLabels: Record<ReportPeriod, string> = {
  DAY: 'Day',
  WEEK: 'Week',
  MONTH: 'Month',
  YEAR: 'Year',
};

const crewRoleLabels: Record<CrewRole, string> = {
  PILOT: 'Pilot',
  FIRST_OFFICER: 'First officer',
  FLIGHT_ATTENDANT: 'Flight attendant',
};

interface ReportFilters {
  from: string;
  to: string;
  period: ReportPeriod;
}

function getDefaultFilters(): ReportFilters {
  const today = getDateInTimeZone(MANILA_TIME_ZONE);
  return { from: `${today.slice(0, 8)}01`, to: today, period: 'DAY' };
}

function addYears(date: string, years: number): string {
  const [year, month, day] = date.split('-').map(Number);
  const targetYear = year + years;
  const lastDay = new Date(Date.UTC(targetYear, month, 0)).getUTCDate();
  const clampedDay = String(Math.min(day, lastDay)).padStart(2, '0');
  return `${targetYear}-${String(month).padStart(2, '0')}-${clampedDay}`;
}

function validateFilters({ from, to }: ReportFilters): string | null {
  if (!from || !to) {
    return 'From and To dates are required.';
  }
  if (from > to) {
    return 'From date must not be after To date.';
  }
  if (to > addYears(from, 5)) {
    return 'Date range cannot exceed 5 years.';
  }
  return null;
}

function getCityTime(instant: string, city: City | undefined): string {
  return city ? formatCityDateTime(instant, city.timezone) : instant;
}

export default function ReportsPage() {
  const [filters, setFilters] = useState<ReportFilters>(getDefaultFilters);
  const [applied, setApplied] = useState<ReportFilters>(getDefaultFilters);
  const [formError, setFormError] = useState<string | null>(null);

  const citiesQuery = useCities();
  const salesQuery = useQuery({
    queryKey: ['reports', 'sales', applied.from, applied.to, applied.period],
    queryFn: () => getSalesReport(applied.from, applied.to, applied.period),
  });
  const crewQuery = useQuery({
    queryKey: ['reports', 'crew-assignments', applied.from, applied.to],
    queryFn: () => getCrewAssignmentsReport(applied.from, applied.to),
  });

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const error = validateFilters(filters);
    setFormError(error);
    if (!error) {
      setApplied({ ...filters });
    }
  }

  const heading = <h1>Reports</h1>;

  if (citiesQuery.isPending) {
    return (
      <section className="reports-page">
        {heading}
        <Loading label="Loading reports..." />
      </section>
    );
  }

  if (citiesQuery.isError || !citiesQuery.data) {
    return (
      <section className="reports-page">
        {heading}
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
    <section className="reports-page">
      {heading}

      <section className="panel" aria-labelledby="report-filters-heading">
        <h2 id="report-filters-heading">Report range</h2>
        <form onSubmit={handleSubmit} noValidate>
          <div className="report-filters">
            <Field id="report-from" label="From (Asia/Manila)">
              <input
                id="report-from"
                type="date"
                value={filters.from}
                onChange={(event) =>
                  setFilters((previous) => ({ ...previous, from: event.target.value }))
                }
              />
            </Field>
            <Field id="report-to" label="To (Asia/Manila)">
              <input
                id="report-to"
                type="date"
                value={filters.to}
                onChange={(event) =>
                  setFilters((previous) => ({ ...previous, to: event.target.value }))
                }
              />
            </Field>
            <Field id="report-period" label="Sales period" hint="Applies to sales rows only.">
              <select
                id="report-period"
                value={filters.period}
                onChange={(event) =>
                  setFilters((previous) => ({
                    ...previous,
                    period: event.target.value as ReportPeriod,
                  }))
                }
              >
                {periods.map((period) => (
                  <option key={period} value={period}>
                    {periodLabels[period]}
                  </option>
                ))}
              </select>
            </Field>
          </div>
          {formError && (
            <div className="report-form-error">
              <ErrorMessage message={formError} />
            </div>
          )}
          <div className="report-filter-actions">
            <button className="button" type="submit">
              Run report
            </button>
          </div>
        </form>
      </section>

      <section className="panel" aria-labelledby="sales-report-heading">
        <h2 id="sales-report-heading">Sales report</h2>

        {salesQuery.isPending && <Loading label="Loading sales report..." />}

        {salesQuery.isError && (
          <div>
            <ErrorMessage message={getErrorMessage(salesQuery.error)} />
            <button
              className="button button-secondary"
              type="button"
              onClick={() => void salesQuery.refetch()}
            >
              Try again
            </button>
          </div>
        )}

        {salesQuery.data && salesQuery.data.length === 0 && (
          <Empty message="No sales rows for this range." />
        )}

        {salesQuery.data && salesQuery.data.length > 0 && (
          <div className="table-wrapper">
            <table>
              <thead>
                <tr>
                  <th scope="col">Period start</th>
                  <th scope="col">Gross</th>
                  <th scope="col">Refunds</th>
                  <th scope="col">Cancellations</th>
                  <th scope="col">Fees</th>
                  <th scope="col">Net</th>
                </tr>
              </thead>
              <tbody>
                {salesQuery.data.map((row) => (
                  <tr key={row.bucket}>
                    <td>
                      {formatDateOnly(row.bucket)}
                      <span className="report-bucket-raw">{row.bucket}</span>
                    </td>
                    <td>{formatMoney(row.gross)}</td>
                    <td>{formatMoney(row.refunds)}</td>
                    <td>{row.cancellations}</td>
                    <td>{formatMoney(row.fees)}</td>
                    <td>{formatMoney(row.net)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <section className="panel" aria-labelledby="crew-report-heading">
        <h2 id="crew-report-heading">Crew assignments</h2>

        {crewQuery.isPending && <Loading label="Loading crew assignments..." />}

        {crewQuery.isError && (
          <div>
            <ErrorMessage message={getErrorMessage(crewQuery.error)} />
            <button
              className="button button-secondary"
              type="button"
              onClick={() => void crewQuery.refetch()}
            >
              Try again
            </button>
          </div>
        )}

        {crewQuery.data && crewQuery.data.length === 0 && (
          <Empty message="No crew assignments in this date range." />
        )}

        {crewQuery.data && crewQuery.data.length > 0 && (
          <div className="table-wrapper">
            <table>
              <thead>
                <tr>
                  <th scope="col">Flight</th>
                  <th scope="col">Route</th>
                  <th scope="col">Departure</th>
                  <th scope="col">Arrival</th>
                  <th scope="col">Crew member</th>
                  <th scope="col">Role</th>
                </tr>
              </thead>
              <tbody>
                {crewQuery.data.map((row) => (
                  <tr key={`${row.scheduleId}-${row.crewMemberId}`}>
                    <td>{row.flightNumber}</td>
                    <td>
                      {getCityName(cities, row.originCityId)} to{' '}
                      {getCityName(cities, row.destinationCityId)}
                    </td>
                    <td>{getCityTime(row.departureAt, findCity(cities, row.originCityId))}</td>
                    <td>{getCityTime(row.arrivalAt, findCity(cities, row.destinationCityId))}</td>
                    <td>
                      {row.firstName} {row.lastName}
                    </td>
                    <td>{crewRoleLabels[row.role]}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </section>
  );
}
