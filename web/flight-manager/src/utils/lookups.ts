import { useQuery } from '@tanstack/react-query';
import {
  getAdditionalItemsPage,
  getCabinClassesPage,
  getCitiesPage,
  getFlightsPage,
} from '../api/reference';
import type { City, Flight, Page } from '../api/types';

export async function fetchAllPages<T>(getPage: (page: number) => Promise<Page<T>>): Promise<T[]> {
  const firstPage = await getPage(0);
  const items = [...firstPage.content];

  for (let page = 1; page < firstPage.totalPages; page += 1) {
    const nextPage = await getPage(page);
    items.push(...nextPage.content);
  }

  return items;
}

export function useCities() {
  return useQuery({
    queryKey: ['reference', 'cities'],
    queryFn: () => fetchAllPages(getCitiesPage),
  });
}

export function useFlights() {
  return useQuery({
    queryKey: ['reference', 'flights'],
    queryFn: () => fetchAllPages(getFlightsPage),
  });
}

export function useAdditionalItems(enabled = true) {
  return useQuery({
    queryKey: ['reference', 'additional-items'],
    queryFn: () => fetchAllPages(getAdditionalItemsPage),
    enabled,
  });
}

export function useCabinClasses() {
  return useQuery({
    queryKey: ['reference', 'cabin-classes'],
    queryFn: () => fetchAllPages(getCabinClassesPage),
  });
}

export function findCity(cities: City[] | undefined, cityId: string): City | undefined {
  return cities?.find((city) => city.id === cityId);
}

export function findFlight(flights: Flight[] | undefined, flightId: string): Flight | undefined {
  return flights?.find((flight) => flight.id === flightId);
}

export function getCityName(cities: City[] | undefined, cityId: string): string {
  return findCity(cities, cityId)?.name ?? cityId;
}

export function getFlightNumber(flights: Flight[] | undefined, flightId: string): string {
  return findFlight(flights, flightId)?.flightNumber ?? flightId;
}
