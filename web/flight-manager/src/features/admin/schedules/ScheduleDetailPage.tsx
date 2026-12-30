import { useState } from 'react';
import type { FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate, useParams } from 'react-router';
import { getErrorMessage } from '../../../api/client';
import { getCrewPage } from '../../../api/crew';
import {
  addCrewAssignment,
  deleteSchedule,
  getSchedule,
  removeCrewAssignment,
} from '../../../api/schedules';
import type { AssignmentRequest, CrewRole } from '../../../api/types';
import Empty from '../../../components/Empty';
import ErrorMessage from '../../../components/ErrorMessage';
import Field from '../../../components/Field';
import Loading from '../../../components/Loading';
import { formatCityDateTime } from '../../../utils/dates';
import { fetchAllPages, findCity, getCityName, useCities } from '../../../utils/lookups';
import { formatMoney } from '../../../utils/money';

const crewRoleLabels: Record<CrewRole, string> = {
  PILOT: 'Pilot',
  FIRST_OFFICER: 'First officer',
  FLIGHT_ATTENDANT: 'Flight attendant',
};

export default function ScheduleDetailPage() {
  const { id } = useParams();
  const scheduleId = id ?? '';
  return <ScheduleDetailContent key={scheduleId} scheduleId={scheduleId} />;
}

function ScheduleDetailContent({ scheduleId }: { scheduleId: string }) {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [notice, setNotice] = useState<string | null>(null);
  const [isConfirmingDelete, setIsConfirmingDelete] = useState(false);
  const [selectedCrewMemberId, setSelectedCrewMemberId] = useState('');
  const [selectedRole, setSelectedRole] = useState<CrewRole | ''>('');
  const [assignmentError, setAssignmentError] = useState<string | null>(null);

  const scheduleQuery = useQuery({
    queryKey: ['schedules', 'admin', 'detail', scheduleId],
    queryFn: () => getSchedule(scheduleId),
    enabled: scheduleId !== '',
  });
  const citiesQuery = useCities();
  const crewQuery = useQuery({
    queryKey: ['crew', 'all'],
    queryFn: () => fetchAllPages(getCrewPage),
  });

  const addMutation = useMutation({
    mutationFn: (body: AssignmentRequest) => addCrewAssignment(scheduleId, body),
    onSuccess: (updatedSchedule) => {
      setSelectedCrewMemberId('');
      setSelectedRole('');
      setAssignmentError(null);
      setNotice('Crew assignment added.');
      queryClient.setQueryData(['schedules', 'admin', 'detail', scheduleId], updatedSchedule);
      void queryClient.invalidateQueries({ queryKey: ['schedules'] });
    },
  });

  const removeMutation = useMutation({
    mutationFn: (crewMemberId: string) => removeCrewAssignment(scheduleId, crewMemberId),
    onSuccess: () => {
      setNotice('Crew assignment removed.');
      void queryClient.invalidateQueries({ queryKey: ['schedules'] });
    },
  });

  const deleteMutation = useMutation({
    mutationFn: () => deleteSchedule(scheduleId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['schedules'] });
      navigate('/admin/schedules', { replace: true });
    },
  });

  if (!scheduleId) {
    return (
      <section className="schedule-detail-page">
        <Link to="/admin/schedules">Back to schedules</Link>
        <h1>Schedule details</h1>
        <Empty message="Schedule not found." />
      </section>
    );
  }

  if (scheduleQuery.isPending || citiesQuery.isPending || crewQuery.isPending) {
    return (
      <section className="schedule-detail-page">
        <Link to="/admin/schedules">Back to schedules</Link>
        <h1>Schedule details</h1>
        <Loading label="Loading schedule..." />
      </section>
    );
  }

  const loadError = scheduleQuery.error ?? citiesQuery.error ?? crewQuery.error;
  if (loadError || !scheduleQuery.data || !citiesQuery.data || !crewQuery.data) {
    return (
      <section className="schedule-detail-page">
        <Link to="/admin/schedules">Back to schedules</Link>
        <h1>Schedule details</h1>
        <ErrorMessage message={getErrorMessage(loadError)} />
        <button
          className="button button-secondary"
          type="button"
          onClick={() => {
            if (scheduleQuery.isError) {
              void scheduleQuery.refetch();
            }
            if (citiesQuery.isError) {
              void citiesQuery.refetch();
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

  const schedule = scheduleQuery.data;
  const cities = citiesQuery.data;
  const crewMembers = crewQuery.data;
  const origin = findCity(cities, schedule.originCityId);
  const destination = findCity(cities, schedule.destinationCityId);

  function handleAddAssignment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (addMutation.isPending) {
      return;
    }
    if (!selectedCrewMemberId || !selectedRole) {
      setAssignmentError('Select a crew member and a role.');
      return;
    }
    setAssignmentError(null);
    setNotice(null);
    removeMutation.reset();
    addMutation.mutate({ crewMemberId: selectedCrewMemberId, role: selectedRole });
  }

  return (
    <section className="schedule-detail-page">
      <Link to="/admin/schedules">Back to schedules</Link>

      <div className="schedule-page-header">
        <h1>Schedule {schedule.flightNumber}</h1>
      </div>

      {notice && (
        <p className="notice" role="status">
          {notice}
        </p>
      )}

      <section className="panel" aria-labelledby="schedule-summary-heading">
        <h2 id="schedule-summary-heading">Summary</h2>
        <dl className="schedule-summary">
          <div>
            <dt>Flight</dt>
            <dd>{schedule.flightNumber}</dd>
          </div>
          <div>
            <dt>Route</dt>
            <dd>
              {getCityName(cities, schedule.originCityId)} to{' '}
              {getCityName(cities, schedule.destinationCityId)}
            </dd>
          </div>
          <div>
            <dt>Departure</dt>
            <dd>
              {origin
                ? formatCityDateTime(schedule.departureAt, origin.timezone)
                : schedule.departureAt}
            </dd>
          </div>
          <div>
            <dt>Arrival</dt>
            <dd>
              {destination
                ? formatCityDateTime(schedule.arrivalAt, destination.timezone)
                : schedule.arrivalAt}
            </dd>
          </div>
        </dl>
      </section>

      <section className="panel" aria-labelledby="schedule-fares-heading">
        <h2 id="schedule-fares-heading">Fares</h2>
        {schedule.fares.length === 0 ? (
          <Empty message="No fares for this schedule." />
        ) : (
          <div className="table-wrapper">
            <table>
              <thead>
                <tr>
                  <th scope="col">Cabin class</th>
                  <th scope="col">Fare price</th>
                  <th scope="col">Seat capacity</th>
                </tr>
              </thead>
              <tbody>
                {schedule.fares.map((fare) => (
                  <tr key={fare.id}>
                    <td>{fare.cabinClassName}</td>
                    <td>{formatMoney(fare.farePrice)}</td>
                    <td>{fare.seatCapacity}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <section className="panel" aria-labelledby="schedule-crew-heading">
        <h2 id="schedule-crew-heading">Crew assignments</h2>

        {schedule.crew.length === 0 ? (
          <Empty message="No crew assigned." />
        ) : (
          <div className="table-wrapper">
            <table>
              <thead>
                <tr>
                  <th scope="col">Name</th>
                  <th scope="col">Role</th>
                  <th scope="col">Actions</th>
                </tr>
              </thead>
              <tbody>
                {schedule.crew.map((assignment) => {
                  const isRemoving =
                    removeMutation.isPending &&
                    removeMutation.variables === assignment.crewMemberId;

                  return (
                    <tr key={assignment.id}>
                      <td>
                        {assignment.firstName} {assignment.lastName}
                      </td>
                      <td>{crewRoleLabels[assignment.role]}</td>
                      <td>
                        <button
                          className="button button-secondary"
                          type="button"
                          onClick={() => {
                            setNotice(null);
                            addMutation.reset();
                            setAssignmentError(null);
                            removeMutation.mutate(assignment.crewMemberId);
                          }}
                          disabled={isRemoving}
                          aria-label={`Remove ${assignment.firstName} ${assignment.lastName}`}
                        >
                          {isRemoving ? 'Removing...' : 'Remove'}
                        </button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}

        {removeMutation.isError && (
          <ErrorMessage message={getErrorMessage(removeMutation.error)} />
        )}
        
        {crewMembers.length === 0 ? (
          <div>
            <Empty message="No crew members available." />
            <Link to="/admin/crew">Manage crew</Link>
          </div>
        ) : (
          <form className="schedule-assignment-form" onSubmit={handleAddAssignment} noValidate>
            <div className="schedule-form-fields">
              <Field id="schedule-add-crew-member" label="Crew member">
                <select
                  id="schedule-add-crew-member"
                  value={selectedCrewMemberId}
                  onChange={(event) => {
                    setSelectedCrewMemberId(event.target.value);
                    setAssignmentError(null);
                    addMutation.reset();
                  }}
                >
                  <option value="">Select crew member</option>
                  {crewMembers.map((crewMember) => (
                    <option key={crewMember.id} value={crewMember.id}>
                      {crewMember.firstName} {crewMember.lastName}
                    </option>
                  ))}
                </select>
              </Field>

              <Field id="schedule-add-crew-role" label="Role">
                <select
                  id="schedule-add-crew-role"
                  value={selectedRole}
                  onChange={(event) => {
                    setSelectedRole(event.target.value as CrewRole | '');
                    setAssignmentError(null);
                    addMutation.reset();
                  }}
                >
                  <option value="">Select role</option>
                  {(Object.keys(crewRoleLabels) as CrewRole[]).map((role) => (
                    <option key={role} value={role}>
                      {crewRoleLabels[role]}
                    </option>
                  ))}
                </select>
              </Field>
            </div>

            <ErrorMessage
              message={
                assignmentError ??
                (addMutation.isError ? getErrorMessage(addMutation.error) : null)
              }
            />

            <button className="button" type="submit" disabled={addMutation.isPending}>
              {addMutation.isPending ? 'Adding...' : 'Add assignment'}
            </button>
          </form>
        )}
      </section>

      <section className="panel" aria-labelledby="schedule-delete-heading">
        <h2 id="schedule-delete-heading">Delete schedule</h2>

        {deleteMutation.isError && (
          <ErrorMessage message={getErrorMessage(deleteMutation.error)} />
        )}

        {!isConfirmingDelete ? (
          <>
            <p>A schedule with bookings cannot be deleted.</p>
            <button
              className="button"
              type="button"
              onClick={() => {
                setNotice(null);
                deleteMutation.reset();
                setIsConfirmingDelete(true);
              }}
            >
              Delete schedule
            </button>
          </>
        ) : (
          <>
            <p className="warning-message" role="status">
              Delete schedule {schedule.flightNumber}? This cannot be undone.
            </p>
            <div className="row-actions">
              <button
                className="button"
                type="button"
                onClick={() => deleteMutation.mutate()}
                disabled={deleteMutation.isPending}
              >
                {deleteMutation.isPending ? 'Deleting...' : 'Confirm delete'}
              </button>
              <button
                className="button button-secondary"
                type="button"
                onClick={() => {
                  deleteMutation.reset();
                  setIsConfirmingDelete(false);
                }}
                disabled={deleteMutation.isPending}
              >
                Cancel
              </button>
            </div>
          </>
        )}
      </section>
    </section>
  );
}
