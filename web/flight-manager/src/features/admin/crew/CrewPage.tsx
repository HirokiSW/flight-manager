import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { getErrorMessage } from '../../../api/client';
import { getCrewPage } from '../../../api/crew';
import type { CrewResponse } from '../../../api/types';
import Empty from '../../../components/Empty';
import ErrorMessage from '../../../components/ErrorMessage';
import Loading from '../../../components/Loading';
import Pagination from '../../../components/Pagination';
import CrewForm from './CrewForm';

function getFullName(crewMember: CrewResponse): string {
  return `${crewMember.firstName} ${crewMember.lastName}`;
}

export default function CrewPage() {
  const queryClient = useQueryClient();
  const [page, setPage] = useState(0);
  const [editingCrewMember, setEditingCrewMember] = useState<CrewResponse | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const crewQuery = useQuery({
    queryKey: ['crew', page],
    queryFn: () => getCrewPage(page),
  });

  function handleSaved(message: string) {
    setNotice(message);
    setEditingCrewMember(null);
    void queryClient.invalidateQueries({ queryKey: ['crew'] });
  }

  function handleEdit(crewMember: CrewResponse) {
    setNotice(null);
    setEditingCrewMember(crewMember);
  }

  function handlePageChange(nextPage: number) {
    setNotice(null);
    setPage(nextPage);
  }

  return (
    <section className="crew-page">
      <h1>Crew</h1>

      {notice && (
        <p className="notice" role="status">
          {notice}
        </p>
      )}

      <div className="crew-layout">
        <section className="panel" aria-labelledby="crew-form-heading">
          <h2 id="crew-form-heading">
            {editingCrewMember ? 'Edit crew member' : 'Add crew member'}
          </h2>
          <CrewForm
            key={editingCrewMember ? editingCrewMember.id : 'new'}
            crewMember={editingCrewMember}
            onStart={() => setNotice(null)}
            onSaved={handleSaved}
            onCancelEdit={() => setEditingCrewMember(null)}
          />
        </section>

        <section className="panel" aria-labelledby="crew-list-heading">
          <h2 id="crew-list-heading">Crew members</h2>

          {crewQuery.isPending && <Loading label="Loading crew..." />}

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

          {crewQuery.data && crewQuery.data.content.length === 0 && (
            <Empty message="No crew members yet." />
          )}

          {crewQuery.data && crewQuery.data.content.length > 0 && (
            <>
              <div className="table-wrapper">
                <table>
                  <thead>
                    <tr>
                      <th scope="col">Name</th>
                      <th scope="col">Actions</th>
                    </tr>
                  </thead>
                  <tbody>
                    {crewQuery.data.content.map((crewMember) => (
                      <tr key={crewMember.id}>
                        <td>{getFullName(crewMember)}</td>
                        <td>
                          <div className="row-actions">
                            <button
                              className="button button-secondary"
                              type="button"
                              onClick={() => handleEdit(crewMember)}
                            >
                              Edit
                            </button>
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              <Pagination
                page={crewQuery.data.page}
                totalPages={crewQuery.data.totalPages}
                onPageChange={handlePageChange}
              />
            </>
          )}
        </section>
      </div>
    </section>
  );
}
