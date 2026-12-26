export interface Train {
  trainId?: number;
  trainNumber: string;
  trainName: string;
  source: string;
  destination: string;
  totalSeats: number;
  availableSeats: number;
  fare: number;
  tatkalQuota?: number;
  tatkalAvailable?: number;
  departureTime?: string;
  arrivalTime?: string;
  durationMinutes?: number;
  distanceKm?: number;
  trainType?: string;
  runsOnDays?: string;
  availableClasses?: string;
  intermediateStations?: string;
  matchedSource?: string;
  matchedDestination?: string;
  segmentDistanceKm?: number;
  segmentDurationMinutes?: number;
  segmentDepartureTime?: string;
  segmentArrivalTime?: string;
  baseSegmentFare?: number;
  dynamicFare?: number;
  dynamicMultiplier?: number;
  pricingTier?: string;
  pricingReason?: string;
  occupancyPercent?: number;
  routeStops?: string[];
}

export interface StationSuggestion {
  stationName: string;
  stationCode: string;
  displayName: string;
  trainCount: number;
  sampleTrains: string[];
  connectedStations: string[];
}

export interface PopularRoute {
  source: string;
  destination: string;
  trainCount: number;
  startingFare: number;
  sampleTrain: string;
  viaNote: string;
}

export interface DynamicFareQuote {
  trainNumber: string;
  trainName: string;
  boardingStation: string;
  destinationStation: string;
  coachClass: string;
  journeyDate: string;
  tatkal: boolean;
  segmentDistanceKm: number;
  fullDistanceKm: number;
  segmentDurationMinutes: number;
  segmentDepartureTime: string;
  segmentArrivalTime: string;
  segmentFraction: number;
  fullRouteBaseFare: number;
  segmentBaseFare: number;
  dynamicMultiplier: number;
  occupancyPercent: number;
  recentDemandCount: number;
  pricingTier: string;
  pricingReason: string;
  dynamicSlUnitFare: number;
  classMultiplier: number;
  classUnitFare: number;
  tatkalSurchargePerSeat: number;
  gstPerSeat: number;
  convenienceFee: number;
  perSeatEstimatedTotal: number;
}

export interface StationStop {
  stationName: string;
  stationCode?: string;
  scheduledTime: string;
  estimatedTime: string;
  scheduledDeparture?: string;
  estimatedDeparture?: string;
  distanceKm: number;
  platformNumber: number;
  delayMinutes?: number;
  haltMinutes?: number;
  stoppingStation?: boolean;
  cancelled?: boolean;
  diverted?: boolean;
  stopStatus: 'PASSED' | 'CURRENT' | 'UPCOMING' | string;
}

export interface TrainStatus {
  trainNumber: string;
  trainName: string;
  trainType?: string;
  status: 'ON_TIME' | 'DELAYED' | 'RUNNING' | 'ARRIVED' | 'NOT_STARTED' | 'CANCELLED' | string;
  delayMinutes: number;
  currentStation: string;
  currentStationCode?: string;
  nextStation: string;
  nextStationCode?: string;
  source: string;
  sourceCode?: string;
  destination: string;
  destinationCode?: string;
  departureTime: string;
  arrivalTime: string;
  percentageComplete: number;
  platformNumber?: number;
  lastUpdated: string;
  journeyDate?: string;
  dataSource?: string;
  statusNote?: string;
  distanceCoveredKm?: number;
  totalDistanceKm?: number;
  latitude?: number | null;
  longitude?: number | null;
  speedKmph?: number | null;
  distanceFromCurrentStationKm?: number | null;
  stops?: StationStop[];
}

export interface RailwayEvent {
  eventId: string;
  eventType: string;
  bookingCategory?: string;
  reservationId?: number;
  pnrNumber?: string;
  trainNumber?: string;
  coachClass?: string;
  seatsBooked?: number;
  totalFare?: number;
  orderId?: string;
  paymentId?: string;
  boardingStation?: string;
  destinationStation?: string;
  status?: string;
  occurredAt?: string;
}

export interface MessagingStatus {
  brokerEnabled: boolean;
  exchange: string;
  deadLetterExchange: string;
  deadLetterQueue: string;
  trainQueue: string;
  activeTrainVelocities: Record<string, number>;
  recentEventCount: number;
  recentEvents: RailwayEvent[];
}
