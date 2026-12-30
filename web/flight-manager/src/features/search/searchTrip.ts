import type { City, ScheduleSearchItem, SearchFare } from '../../api/types';
import { formatDuration } from '../../utils/dates';
import { getCityName } from '../../utils/lookups';

export interface TripLeg {
  scheduleId: string;
  fareId: string;
  flightId: string;
  flightNumber: string;
  originCityId: string;
  destinationCityId: string;
  departureAt: string;
  arrivalAt: string;
  durationMinutes: number;
  cabinClassId: string;
  cabinClassName: string;
  farePrice: number;
  seatsLeft: number;
}

const STORAGE_KEY = 'flight-manager.trip';

function isTripLeg(value: unknown): value is TripLeg {
  if (typeof value !== 'object' || value === null) {
    return false;
  }

  const leg = value as Record<string, unknown>;
  return (
    typeof leg.scheduleId === 'string' &&
    typeof leg.fareId === 'string' &&
    typeof leg.flightId === 'string' &&
    typeof leg.flightNumber === 'string' &&
    typeof leg.originCityId === 'string' &&
    typeof leg.destinationCityId === 'string' &&
    typeof leg.departureAt === 'string' &&
    typeof leg.arrivalAt === 'string' &&
    typeof leg.durationMinutes === 'number' &&
    typeof leg.cabinClassId === 'string' &&
    typeof leg.cabinClassName === 'string' &&
    typeof leg.farePrice === 'number' &&
    typeof leg.seatsLeft === 'number'
  );
}

export function loadTrip(): TripLeg[] {
  try {
    const stored = window.sessionStorage.getItem(STORAGE_KEY);
    if (!stored) {
      return [];
    }
    const parsed: unknown = JSON.parse(stored);
    return Array.isArray(parsed) ? parsed.filter(isTripLeg) : [];
  } catch {
    return [];
  }
}

export function saveTrip(trip: TripLeg[]): void {
  try {
    window.sessionStorage.setItem(STORAGE_KEY, JSON.stringify(trip));
  } catch {
    // Ignore storage failures; the trip still works for this page load.
  }
}

export function clearTrip(): void {
  try {
    window.sessionStorage.removeItem(STORAGE_KEY);
  } catch {
    // Ignore storage failures.
  }
}

export function createTripLeg(schedule: ScheduleSearchItem, fare: SearchFare): TripLeg {
  return {
    scheduleId: schedule.id,
    fareId: fare.id,
    flightId: schedule.flightId,
    flightNumber: schedule.flightNumber,
    originCityId: schedule.originCityId,
    destinationCityId: schedule.destinationCityId,
    departureAt: schedule.departureAt,
    arrivalAt: schedule.arrivalAt,
    durationMinutes: schedule.durationMinutes,
    cabinClassId: fare.cabinClassId,
    cabinClassName: fare.cabinClassName,
    farePrice: fare.farePrice,
    seatsLeft: fare.seatsLeft,
  };
}

export function isScheduleInTrip(trip: TripLeg[], scheduleId: string): boolean {
  return trip.some((leg) => leg.scheduleId === scheduleId);
}

export function getConnectionWarning(
  previous: TripLeg,
  current: TripLeg,
  cities: City[] | undefined,
): string | null {
  if (previous.destinationCityId !== current.originCityId) {
    return `City mismatch: this flight departs from ${getCityName(
      cities,
      current.originCityId,
    )}, but the previous flight arrives in ${getCityName(cities, previous.destinationCityId)}.`;
  }

  const differenceMs =
    new Date(current.departureAt).getTime() - new Date(previous.arrivalAt).getTime();

  if (differenceMs < 0) {
    return 'This flight departs before the previous flight arrives.';
  }

  const layoverMinutes = Math.floor(differenceMs / 60000);
  if (layoverMinutes < 60) {
    return `Layover is ${formatDuration(layoverMinutes)}, less than the 1 hour minimum.`;
  }

  return null;
}
