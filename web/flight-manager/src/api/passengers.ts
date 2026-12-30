import { request } from './client';
import type { Page, PassengerRequest, PassengerResponse } from './types';

const PAGE_SIZE = 20;

export function getPassengersPage(page: number): Promise<Page<PassengerResponse>> {
  return request<Page<PassengerResponse>>(`/api/passengers?page=${page}&size=${PAGE_SIZE}`);
}

export function createPassenger(body: PassengerRequest): Promise<PassengerResponse> {
  return request<PassengerResponse>('/api/passengers', { method: 'POST', body });
}

export function updatePassenger(
  id: string,
  body: PassengerRequest,
): Promise<PassengerResponse> {
  return request<PassengerResponse>(`/api/passengers/${id}`, { method: 'PUT', body });
}

export function deletePassenger(id: string): Promise<void> {
  return request<void>(`/api/passengers/${id}`, { method: 'DELETE' });
}
