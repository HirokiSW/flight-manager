import { request } from './client';
import type { CrewRequest, CrewResponse, Page } from './types';

const PAGE_SIZE = 20;

export function getCrewPage(page: number): Promise<Page<CrewResponse>> {
  return request<Page<CrewResponse>>(`/api/crew?page=${page}&size=${PAGE_SIZE}`);
}

export function createCrew(body: CrewRequest): Promise<CrewResponse> {
  return request<CrewResponse>('/api/crew', { method: 'POST', body });
}

export function updateCrew(id: string, body: CrewRequest): Promise<CrewResponse> {
  return request<CrewResponse>(`/api/crew/${id}`, { method: 'PUT', body });
}
