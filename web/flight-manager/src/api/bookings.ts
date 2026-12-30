import { request } from './client';
import type { Booking, BookingRequest } from './types';

export function createBooking(body: BookingRequest): Promise<Booking> {
  return request<Booking>('/api/bookings', { method: 'POST', body });
}
