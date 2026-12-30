import { request } from './client';
import type {
  AssignmentRequest,
  Page,
  ScheduleRequest,
  ScheduleResponse,
} from './types';

const PAGE_SIZE = 20;

export function getSchedulesPage(page: number): Promise<Page<ScheduleResponse>> {
  return request<Page<ScheduleResponse>>(`/api/schedules?page=${page}&size=${PAGE_SIZE}`);
}

export function getSchedule(id: string): Promise<ScheduleResponse> {
  return request<ScheduleResponse>(`/api/schedules/${id}`);
}

export function createSchedule(body: ScheduleRequest): Promise<ScheduleResponse> {
  return request<ScheduleResponse>('/api/schedules', { method: 'POST', body });
}

export function deleteSchedule(id: string): Promise<void> {
  return request<void>(`/api/schedules/${id}`, { method: 'DELETE' });
}

export function addCrewAssignment(
  scheduleId: string,
  body: AssignmentRequest,
): Promise<ScheduleResponse> {
  return request<ScheduleResponse>(`/api/schedules/${scheduleId}/crew`, {
    method: 'POST',
    body,
  });
}

export function removeCrewAssignment(scheduleId: string, crewMemberId: string): Promise<void> {
  return request<void>(`/api/schedules/${scheduleId}/crew/${crewMemberId}`, {
    method: 'DELETE',
  });
}
