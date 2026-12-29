import { request } from './client';
import type { City, Flight, Page } from './types';

const PAGE_SIZE = 100;

export function getCitiesPage(page: number): Promise<Page<City>> {
  return request<Page<City>>(`/api/cities?page=${page}&size=${PAGE_SIZE}`, { auth: false });
}

export function getFlightsPage(page: number): Promise<Page<Flight>> {
  return request<Page<Flight>>(`/api/flights?page=${page}&size=${PAGE_SIZE}`, { auth: false });
}
