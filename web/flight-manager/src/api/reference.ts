import { request } from './client';
import type { AdditionalItem, CabinClass, City, Flight, Page } from './types';

const PAGE_SIZE = 100;

export function getCitiesPage(page: number): Promise<Page<City>> {
  return request<Page<City>>(`/api/cities?page=${page}&size=${PAGE_SIZE}`, { auth: false });
}

export function getFlightsPage(page: number): Promise<Page<Flight>> {
  return request<Page<Flight>>(`/api/flights?page=${page}&size=${PAGE_SIZE}`, { auth: false });
}

export function getAdditionalItemsPage(page: number): Promise<Page<AdditionalItem>> {
  return request<Page<AdditionalItem>>(`/api/additional-items?page=${page}&size=${PAGE_SIZE}`, {
    auth: false,
  });
}

export function getCabinClassesPage(page: number): Promise<Page<CabinClass>> {
  return request<Page<CabinClass>>(`/api/cabin-classes?page=${page}&size=${PAGE_SIZE}`, {
    auth: false,
  });
}
