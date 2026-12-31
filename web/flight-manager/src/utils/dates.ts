export function formatCityDateTime(instant: string, timezone: string): string {
  return new Intl.DateTimeFormat('en-PH', {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
    timeZone: timezone,
    timeZoneName: 'short',
  }).format(new Date(instant));
}

export function formatCityDate(instant: string, timezone: string): string {
  return new Intl.DateTimeFormat('en-PH', {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    timeZone: timezone,
  }).format(new Date(instant));
}

export function formatCityTime(instant: string, timezone: string): string {
  return new Intl.DateTimeFormat('en-PH', {
    hour: 'numeric',
    minute: '2-digit',
    timeZone: timezone,
    timeZoneName: 'short',
  }).format(new Date(instant));
}

function getZonedParts(instant: number, timezone: string): Record<string, number> {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: timezone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hourCycle: 'h23',
  }).formatToParts(new Date(instant));
  const values: Record<string, number> = {};
  for (const part of parts) {
    if (part.type !== 'literal') {
      values[part.type] = Number(part.value);
    }
  }
  return values;
}

function getTimeZoneOffsetMs(instant: number, timezone: string): number {
  const parts = getZonedParts(instant, timezone);
  const zonedAsUtc = Date.UTC(
    parts.year,
    parts.month - 1,
    parts.day,
    parts.hour,
    parts.minute,
    parts.second,
  );
  return zonedAsUtc - instant;
}

export function cityLocalDateTimeToIso(value: string, timezone: string): string | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})$/.exec(value);
  if (!match) {
    return null;
  }

  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const hour = Number(match[4]);
  const minute = Number(match[5]);
  const utcGuess = Date.UTC(year, month - 1, day, hour, minute);

  try {
    const firstOffset = getTimeZoneOffsetMs(utcGuess, timezone);
    let instant = utcGuess - firstOffset;
    const secondOffset = getTimeZoneOffsetMs(instant, timezone);
    if (secondOffset !== firstOffset) {
      instant = utcGuess - secondOffset;
    }

    const checked = getZonedParts(instant, timezone);
    if (
      checked.year !== year ||
      checked.month !== month ||
      checked.day !== day ||
      checked.hour !== hour ||
      checked.minute !== minute
    ) {
      return null;
    }
    return new Date(instant).toISOString();
  } catch {
    return null;
  }
}

export function addMinutesToInstant(instant: string, minutes: number): string | null {
  const start = Date.parse(instant);
  if (Number.isNaN(start)) {
    return null;
  }

  const arrival = new Date(start + minutes * 60000);
  if (Number.isNaN(arrival.getTime())) {
    return null;
  }
  return arrival.toISOString();
}

export function getDateInTimeZone(timezone: string): string {
  const parts = getZonedParts(Date.now(), timezone);
  const month = String(parts.month).padStart(2, '0');
  const day = String(parts.day).padStart(2, '0');
  return `${parts.year}-${month}-${day}`;
}

export function formatDateOnly(date: string): string {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(date);
  if (!match) {
    return date;
  }
  const utcDate = new Date(Date.UTC(Number(match[1]), Number(match[2]) - 1, Number(match[3])));
  return new Intl.DateTimeFormat('en-PH', {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    timeZone: 'UTC',
  }).format(utcDate);
}

export function formatDuration(minutes: number): string {
  if (minutes <= 0) {
    return '0m';
  }

  const hours = Math.floor(minutes / 60);
  const remainingMinutes = minutes % 60;

  if (hours === 0) {
    return `${remainingMinutes}m`;
  }
  if (remainingMinutes === 0) {
    return `${hours}h`;
  }
  return `${hours}h ${remainingMinutes}m`;
}
