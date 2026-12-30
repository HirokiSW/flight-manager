import { request } from './client';
import type { Booking, BookingRequest, BookingStatus, Page } from './types';

const PAGE_SIZE = 20;

export interface BookingListParams {
  page: number;
  passengerId?: string;
  status?: BookingStatus;
  date?: string;
}

export function createBooking(body: BookingRequest): Promise<Booking> {
  return request<Booking>('/api/bookings', { method: 'POST', body });
}

export function getBookingsPage(params: BookingListParams): Promise<Page<Booking>> {
  const query = new URLSearchParams();
  query.set('page', String(params.page));
  query.set('size', String(PAGE_SIZE));

  if (params.passengerId) {
    query.set('passengerId', params.passengerId);
  }
  if (params.status) {
    query.set('status', params.status);
  }
  if (params.date) {
    query.set('date', params.date);
  }

  return request<Page<Booking>>(`/api/bookings?${query.toString()}`);
}

export function getBooking(id: string): Promise<Booking> {
  return request<Booking>(`/api/bookings/${id}`);
}

export function cancelBooking(id: string): Promise<Booking> {
  return request<Booking>(`/api/bookings/${id}/cancel`, { method: 'POST' });
}
