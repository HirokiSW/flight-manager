import { request } from './client';
import type { Page, ScheduleSearchItem } from './types';

const PAGE_SIZE = 20;

interface SearchSchedulesParams {
  originCityId: string;
  destinationCityId: string;
  date: string;
  page: number;
}

export function searchSchedules({
  originCityId,
  destinationCityId,
  date,
  page,
}: SearchSchedulesParams): Promise<Page<ScheduleSearchItem>> {
  const params = new URLSearchParams();
  params.set('originCityId', originCityId);
  if (destinationCityId) {
    params.set('destinationCityId', destinationCityId);
  }
  if (date) {
    params.set('date', date);
  }
  params.set('page', String(page));
  params.set('size', String(PAGE_SIZE));

  return request<Page<ScheduleSearchItem>>(`/api/schedules/search?${params.toString()}`, {
    auth: false,
  });
}
