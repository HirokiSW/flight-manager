export type Role = 'CUSTOMER' | 'ADMIN';
export type Gender = 'MALE' | 'FEMALE' | 'OTHER' | 'PREFER_NOT_TO_SAY';
export type CrewRole = 'PILOT' | 'FIRST_OFFICER' | 'FLIGHT_ATTENDANT';
export type BookingStatus = 'CONFIRMED' | 'CANCELLED';
export type ReportPeriod = 'DAY' | 'WEEK' | 'MONTH' | 'YEAR';

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface ApiError {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  details: string[] | null;
}

export interface RegisterRequest {
  email: string;
  password: string;
}

export interface RegisterResponse {
  id: string;
  email: string;
  role: Role;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface LoginResponse {
  token: string;
  expiresAt: string;
  role: Role;
}

export interface MeResponse {
  id: string;
  email: string;
  role: Role;
}

export interface City {
  id: string;
  name: string;
  country: string;
  timezone: string;
}

export interface Flight {
  id: string;
  flightNumber: string;
  originCityId: string;
  destinationCityId: string;
}

export interface CabinClass {
  id: string;
  name: string;
}

export interface AdditionalItem {
  id: string;
  description: string;
  unitPrice: number;
}

export interface SearchFare {
  id: string;
  cabinClassId: string;
  cabinClassName: string;
  farePrice: number;
  seatsLeft: number;
}

export interface ScheduleSearchItem {
  id: string;
  flightId: string;
  flightNumber: string;
  originCityId: string;
  destinationCityId: string;
  departureAt: string;
  arrivalAt: string;
  durationMinutes: number;
  fares: SearchFare[];
}

export interface FareRequest {
  cabinClassId: string;
  farePrice: number;
  seatCapacity: number;
}

export interface AssignmentRequest {
  crewMemberId: string;
  role: CrewRole;
}

export interface ScheduleRequest {
  flightId: string;
  departureAt: string;
  arrivalAt: string;
  fares: FareRequest[];
  crew: AssignmentRequest[];
}

export interface FareResponse {
  id: string;
  cabinClassId: string;
  cabinClassName: string;
  farePrice: number;
  seatCapacity: number;
}

export interface CrewAssignmentResponse {
  id: string;
  crewMemberId: string;
  firstName: string;
  lastName: string;
  role: CrewRole;
}

export interface ScheduleResponse {
  id: string;
  flightId: string;
  flightNumber: string;
  originCityId: string;
  destinationCityId: string;
  departureAt: string;
  arrivalAt: string;
  fares: FareResponse[];
  crew: CrewAssignmentResponse[];
}

export interface CrewRequest {
  firstName: string;
  lastName: string;
}

export interface CrewResponse {
  id: string;
  firstName: string;
  lastName: string;
}

export interface PassengerRequest {
  firstName: string;
  lastName: string;
  middleInitial?: string;
  birthDate: string;
  gender: Gender;
}

export interface PassengerResponse {
  id: string;
  userId: string;
  firstName: string;
  lastName: string;
  middleInitial: string | null;
  birthDate: string;
  gender: Gender;
}

export interface BookingAddOnRequest {
  itemId: string;
  quantity: number;
}

export interface BookingRequest {
  passengerId: string;
  legs: string[];
  addOns?: BookingAddOnRequest[];
}

export interface BookingPassenger {
  id: string;
  firstName: string;
  lastName: string;
  middleInitial: string | null;
  birthDate: string;
  gender: Gender;
}

export interface BookingLeg {
  id: string;
  legOrder: number;
  scheduleCabinClassId: string;
  flightScheduleId: string;
  flightNumber: string;
  cabinClassId: string;
  cabinClassName: string;
  originCityId: string;
  destinationCityId: string;
  departureAt: string;
  arrivalAt: string;
  segmentCost: number;
}

export interface BookingAddOn {
  id: string;
  additionalItemId: string;
  description: string;
  quantity: number;
  unitPriceAtBooking: number;
  lineTotal: number;
}

export interface Booking {
  id: string;
  reference: string;
  status: BookingStatus;
  passenger: BookingPassenger;
  legs: BookingLeg[];
  addOns: BookingAddOn[];
  totalCost: number;
  bookedAt: string;
  cancelledAt: string | null;
  refundAmount: number | null;
}

export interface SalesReportRow {
  bucket: string;
  gross: number;
  refunds: number;
  cancellations: number;
  fees: number;
  net: number;
}

export interface CrewAssignmentReportRow {
  scheduleId: string;
  flightId: string;
  flightNumber: string;
  originCityId: string;
  destinationCityId: string;
  departureAt: string;
  arrivalAt: string;
  crewMemberId: string;
  firstName: string;
  lastName: string;
  role: CrewRole;
}
