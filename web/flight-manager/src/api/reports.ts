import { request } from './client';
import type { CrewAssignmentReportRow, ReportPeriod, SalesReportRow } from './types';

export function getSalesReport(
  from: string,
  to: string,
  period: ReportPeriod,
): Promise<SalesReportRow[]> {
  const params = new URLSearchParams();
  params.set('from', from);
  params.set('to', to);
  params.set('period', period);
  return request<SalesReportRow[]>(`/api/reports/sales?${params.toString()}`);
}

export function getCrewAssignmentsReport(
  from: string,
  to: string,
): Promise<CrewAssignmentReportRow[]> {
  const params = new URLSearchParams();
  params.set('from', from);
  params.set('to', to);
  return request<CrewAssignmentReportRow[]>(`/api/reports/crew-assignments?${params.toString()}`);
}
