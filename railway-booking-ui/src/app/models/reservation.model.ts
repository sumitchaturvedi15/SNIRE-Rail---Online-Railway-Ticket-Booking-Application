export type ReservationStatus =
  | 'PENDING_PAYMENT'
  | 'CONFIRMED'
  | 'RAC'
  | 'WAITLIST'
  | 'CANCELLED'
  | string;
export type BookingType = 'GENERAL' | 'TATKAL' | 'RAC' | 'WAITLIST' | 'TATKAL_WAITLIST' | string;
export type CoachClass = 'SL' | '3A' | '2A' | '1A' | 'CC' | string;
export type BerthType =
  | 'LOWER'
  | 'MIDDLE'
  | 'UPPER'
  | 'SIDE_LOWER'
  | 'SIDE_UPPER'
  | 'WINDOW'
  | 'AISLE'
  | 'RAC_SIDE_LOWER'
  | 'WAITLIST'
  | string;

export interface PassengerAllocation {
  id?: number;
  passengerName: string;
  age?: number;
  gender?: string;
  berthPreference?: string;
  coachNumber?: string;
  berthNumber?: string;
  berthType?: BerthType;
  passengerStatus?: string;
  waitlistPosition?: number;
}

export interface Reservation {
  reservationId?: number;
  trainNumber: string;
  passengerName: string;
  seatsBooked: number;
  status?: ReservationStatus;
  pnrNumber?: string;
  coachClass?: CoachClass;
  berthType?: BerthType;
  coachNumber?: string;
  berthNumber?: string;
  allocatedBerthsSummary?: string;
  isTatkal?: boolean;
  passengerAge?: number;
  passengerGender?: string;
  boardingStation?: string;
  destinationStation?: string;
  journeyDate?: string;
  bookingType?: BookingType;
  waitlistNumber?: number;
  berthPreference?: string;
  baseFare?: number;
  gstAmount?: number;
  convenienceFee?: number;
  totalFare?: number;
  dynamicMultiplier?: number;
  pricingTier?: string;
  pricingNote?: string;
  confirmationProbability?: number;
  bookedBy?: string;
  createdAt?: string;
  passengers?: PassengerAllocation[];
}

export interface BookTicketRequest {
  trainNumber: string;
  passengerName: string;
  seatsBooked: number;
  coachClass?: CoachClass;
  berthPreference?: string;
  passengerAge?: number;
  passengerGender?: string;
  boardingStation?: string;
  destinationStation?: string;
  journeyDate?: string;
  isTatkal?: boolean;
  bookingType?: string;
  passengers?: Array<{
    passengerName: string;
    age: number;
    gender: string;
    berthPreference: string;
  }>;
}

export interface BerthSlot {
  coachNumber: string;
  berthNumber: number;
  berthType: BerthType;
  bayNumber: number;
  occupied: boolean;
  seniorFriendly: boolean;
}

export interface CoachMap {
  trainNumber: string;
  journeyDate: string;
  coachClass: CoachClass;
  coachPrefix: string;
  berthsPerCoach: number;
  baySize: number;
  coachNumbers: string[];
  berths: BerthSlot[];
  occupiedCount: number;
  totalCapacity: number;
}

export interface TatkalBookingRequest {
  trainNumber: string;
  passengerName: string;
  passengerAge?: number;
  passengerGender?: string;
  seatsBooked: number;
  coachClass: CoachClass;
  berthPreference?: string;
  boardingStation: string;
  destinationStation: string;
  journeyDate: string;
  demoBypassWindow?: boolean;
  passengers?: Array<{
    passengerName: string;
    age: number;
    gender: string;
    berthPreference: string;
  }>;
}

export interface TatkalReservation {
  tatkalId?: number;
  trainNumber: string;
  passengerName: string;
  passengerAge?: number;
  passengerGender?: string;
  seatsBooked: number;
  coachClass?: string;
  berthType?: string;
  coachNumber?: string;
  berthNumber?: string;
  allocatedBerthsSummary?: string;
  berthPreference?: string;
  boardingStation?: string;
  destinationStation?: string;
  journeyDate?: string;
  baseFare?: number;
  tatkalSurcharge?: number;
  gstAmount?: number;
  convenienceFee?: number;
  totalFare?: number;
  dynamicMultiplier?: number;
  pricingTier?: string;
  pricingNote?: string;
  status?: string;
  pnrNumber?: string;
  bookingTime?: string;
  waitlistNumber?: number;
  bookingType?: string;
  confirmationProbability?: number;
  bookedBy?: string;
  passengers?: PassengerAllocation[];
}

export interface TatkalWindowStatus {
  open: boolean;
  statusLabel: 'OPEN' | 'NOT_YET_OPEN' | 'CLOSED' | string;
  message: string;
  coachClass: string;
  opensAt: string;
  closesAt: string;
  serverTime: string;
  tatkalAvailable: number;
  tatkalQuota: number;
}
