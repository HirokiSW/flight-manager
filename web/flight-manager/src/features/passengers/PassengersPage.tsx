import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiRequestError, getErrorMessage } from '../../api/client';
import { deletePassenger, getPassengersPage } from '../../api/passengers';
import type { Gender, PassengerResponse } from '../../api/types';
import Empty from '../../components/Empty';
import ErrorMessage from '../../components/ErrorMessage';
import Loading from '../../components/Loading';
import Pagination from '../../components/Pagination';
import PassengerForm from './PassengerForm';

const genderLabels: Record<Gender, string> = {
  MALE: 'Male',
  FEMALE: 'Female',
  OTHER: 'Other',
  PREFER_NOT_TO_SAY: 'Prefer not to say',
};

function getFullName(passenger: PassengerResponse): string {
  const middle = passenger.middleInitial ? ` ${passenger.middleInitial}` : '';
  return `${passenger.firstName}${middle} ${passenger.lastName}`;
}

function getDeleteErrorMessage(error: unknown): string {
  if (error instanceof ApiRequestError && error.code === 'DATA_CONFLICT') {
    return 'This passenger has bookings and cannot be deleted.';
  }
  return getErrorMessage(error);
}

export default function PassengersPage() {
  const queryClient = useQueryClient();
  const [page, setPage] = useState(0);
  const [editingPassenger, setEditingPassenger] = useState<PassengerResponse | null>(null);
  const [confirmingId, setConfirmingId] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const passengersQuery = useQuery({
    queryKey: ['passengers', page],
    queryFn: () => getPassengersPage(page),
  });

  const deleteMutation = useMutation({
    mutationFn: deletePassenger,
    onSuccess: (_data, deletedId) => {
      setConfirmingId(null);
      setNotice('Passenger deleted.');
      if (editingPassenger?.id === deletedId) {
        setEditingPassenger(null);
      }
      if (passengersQuery.data?.content.length === 1 && page > 0) {
        setPage(page - 1);
      }
      void queryClient.invalidateQueries({ queryKey: ['passengers'] });
    },
  });

  function handleSaved(message: string) {
    setNotice(message);
    setEditingPassenger(null);
    void queryClient.invalidateQueries({ queryKey: ['passengers'] });
  }

  function handleEdit(passenger: PassengerResponse) {
    setNotice(null);
    setConfirmingId(null);
    deleteMutation.reset();
    setEditingPassenger(passenger);
  }

  function handleDeleteClick(passengerId: string) {
    setNotice(null);
    deleteMutation.reset();
    setConfirmingId(passengerId);
  }

  function handleCancelDelete() {
    setConfirmingId(null);
    deleteMutation.reset();
  }

  function handlePageChange(nextPage: number) {
    setNotice(null);
    setConfirmingId(null);
    deleteMutation.reset();
    setPage(nextPage);
  }

  return (
    <section className="passengers-page">
      <h1>Passengers</h1>

      {notice && (
        <p className="notice" role="status">
          {notice}
        </p>
      )}

      <div className="passengers-layout">
        <section className="panel" aria-labelledby="passenger-form-heading">
          <h2 id="passenger-form-heading">
            {editingPassenger ? 'Edit passenger' : 'Add passenger'}
          </h2>
          <PassengerForm
            key={editingPassenger ? editingPassenger.id : 'new'}
            passenger={editingPassenger}
            onStart={() => setNotice(null)}
            onSaved={handleSaved}
            onCancelEdit={() => setEditingPassenger(null)}
          />
        </section>

        <section className="panel" aria-labelledby="passenger-list-heading">
          <h2 id="passenger-list-heading">Saved passengers</h2>

          {passengersQuery.isPending && <Loading label="Loading passengers..." />}

          {passengersQuery.isError && (
            <div>
              <ErrorMessage message={getErrorMessage(passengersQuery.error)} />
              <button
                className="button button-secondary"
                type="button"
                onClick={() => void passengersQuery.refetch()}
              >
                Try again
              </button>
            </div>
          )}

          {passengersQuery.data && passengersQuery.data.content.length === 0 && (
            <Empty message="No passengers yet." />
          )}

          {passengersQuery.data && passengersQuery.data.content.length > 0 && (
            <>
              <div className="table-wrapper">
                <table>
                  <thead>
                    <tr>
                      <th scope="col">Name</th>
                      <th scope="col">Birth date</th>
                      <th scope="col">Gender</th>
                      <th scope="col">Actions</th>
                    </tr>
                  </thead>
                  <tbody>
                    {passengersQuery.data.content.map((passenger) => {
                      const isConfirming = confirmingId === passenger.id;
                      const isDeleting =
                        deleteMutation.isPending && deleteMutation.variables === passenger.id;
                      const fullName = getFullName(passenger);

                      return (
                        <tr key={passenger.id}>
                          <td>{fullName}</td>
                          <td>{passenger.birthDate}</td>
                          <td>{genderLabels[passenger.gender]}</td>
                          <td>
                            {isConfirming ? (
                              <div>
                                <p className="warning-message" role="status">
                                  Delete {fullName}?
                                </p>
                                {deleteMutation.isError && (
                                  <ErrorMessage
                                    message={getDeleteErrorMessage(deleteMutation.error)}
                                  />
                                )}
                                <div className="row-actions">
                                  <button
                                    className="button"
                                    type="button"
                                    onClick={() => deleteMutation.mutate(passenger.id)}
                                    disabled={isDeleting}
                                  >
                                    {isDeleting ? 'Deleting...' : 'Confirm delete'}
                                  </button>
                                  <button
                                    className="button button-secondary"
                                    type="button"
                                    onClick={handleCancelDelete}
                                    disabled={isDeleting}
                                  >
                                    Cancel
                                  </button>
                                </div>
                              </div>
                            ) : (
                              <div className="row-actions">
                                <button
                                  className="button button-secondary"
                                  type="button"
                                  onClick={() => handleEdit(passenger)}
                                >
                                  Edit
                                </button>
                                <button
                                  className="button button-secondary"
                                  type="button"
                                  onClick={() => handleDeleteClick(passenger.id)}
                                >
                                  Delete
                                </button>
                              </div>
                            )}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>

              <Pagination
                page={passengersQuery.data.page}
                totalPages={passengersQuery.data.totalPages}
                onPageChange={handlePageChange}
              />
            </>
          )}
        </section>
      </div>
    </section>
  );
}
