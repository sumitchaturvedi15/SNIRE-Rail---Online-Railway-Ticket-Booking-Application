import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { catchError, forkJoin, of } from 'rxjs';
import { ToastService } from '../../../core/services/toast.service';
import { extractApiError } from '../../../core/utils/error-message.util';
import { PassengerAllocation, Reservation, TatkalReservation } from '../../../models/reservation.model';
import { AuthApiService } from '../../../services/auth-api.service';
import { ReservationApiService } from '../../../services/reservation-api.service';
import { TatkalApiService } from '../../../services/tatkal-api.service';
import { TrainApiService } from '../../../services/train-api.service';
import { EticketComponent, UnifiedTicketView } from '../../../shared/components/eticket/eticket.component';
import { PaymentModalComponent } from '../../../shared/components/payment-modal/payment-modal.component';

type StatusFilter = 'ALL' | 'CONFIRMED' | 'RAC' | 'WAITLIST' | 'PENDING_PAYMENT' | 'CANCELLED';
type ScopeFilter = 'ALL' | 'MINE';

export interface DisplayBooking {
  id: number;
  isTatkalRecord: boolean;
  trainNumber: string;
  passengerName: string;
  seatsBooked: number;
  status: string;
  pnrNumber: string;
  coachClass: string;
  coachNumber: string;
  berthNumber: string;
  berthType: string;
  allocatedBerthsSummary: string;
  boardingStation: string;
  destinationStation: string;
  journeyDate?: string;
  bookingType: string;
  waitlistNumber?: number;
  confirmationProbability: number;
  baseFare?: number;
  tatkalSurcharge?: number;
  gstAmount?: number;
  convenienceFee?: number;
  totalFare?: number;
  dynamicMultiplier?: number;
  pricingTier?: string;
  pricingNote?: string;
  bookedBy?: string;
  passengers?: PassengerAllocation[];
  rawReservation: Reservation;
}

@Component({
  selector: 'app-reservation-list',
  imports: [FormsModule, DatePipe, PaymentModalComponent, EticketComponent],
  templateUrl: './reservation-list.component.html',
  styleUrl: './reservation-list.component.css',
})
export class ReservationListComponent implements OnInit {
  private readonly reservationApi = inject(ReservationApiService);
  private readonly tatkalApi = inject(TatkalApiService);
  private readonly trainApi = inject(TrainApiService);
  private readonly toast = inject(ToastService);
  readonly auth = inject(AuthApiService);

  readonly bookings = signal<DisplayBooking[]>([]);
  readonly loading = signal(true);
  readonly errorMessage = signal('');
  readonly statusFilter = signal<StatusFilter>('ALL');
  readonly scopeFilter = signal<ScopeFilter>('MINE');
  readonly searchQuery = signal('');
  readonly activeSearchNote = signal('');
  readonly busyKey = signal<string | null>(null);
  readonly confirmingCancelKey = signal<string | null>(null);
  readonly ticketModal = signal<UnifiedTicketView | null>(null);
  readonly payContext = signal<{
    reservation: Reservation;
    amount: number;
    category: 'REGULAR' | 'TATKAL';
  } | null>(null);

  readonly scopedBookings = computed(() => {
    const list = this.bookings();
    if (!this.auth.isAdmin() || this.scopeFilter() === 'MINE') {
      const currentUser = this.auth.username().trim().toLowerCase();
      return list.filter((b) => {
        if (b.bookedBy && b.bookedBy.trim().toLowerCase() === currentUser) return true;
        return this.reservationApi.isUserReservation(b.rawReservation, this.auth.username());
      });
    }
    return list;
  });

  readonly filteredReservations = computed(() => {
    const filter = this.statusFilter();
    const query = this.searchQuery().trim().toLowerCase();
    return this.scopedBookings().filter((r) => {
      const st = (r.status || '').toUpperCase();
      const bt = (r.bookingType || '').toUpperCase();
      const matchesStatus =
        filter === 'ALL' ||
        st === filter ||
        (filter === 'RAC' && bt === 'RAC' && st !== 'CANCELLED') ||
        (filter === 'WAITLIST' && bt.includes('WAITLIST') && st !== 'CANCELLED');
      if (!matchesStatus) return false;
      if (!query) return true;
      const paxMatch = (r.passengers || []).some((p) =>
        (p.passengerName || '').toLowerCase().includes(query),
      );
      return (
        r.pnrNumber.toLowerCase().includes(query) ||
        r.passengerName.toLowerCase().includes(query) ||
        paxMatch ||
        r.trainNumber.toLowerCase().includes(query) ||
        r.allocatedBerthsSummary.toLowerCase().includes(query) ||
        String(r.id).includes(query)
      );
    });
  });

  readonly counts = computed(() => {
    const list = this.scopedBookings();
    return {
      all: list.length,
      confirmed: list.filter((r) => r.status === 'CONFIRMED').length,
      rac: list.filter((r) => r.status !== 'CANCELLED' && (r.status === 'RAC' || r.bookingType === 'RAC')).length,
      waitlist: list.filter(
        (r) => r.status !== 'CANCELLED' && (r.status === 'WAITLIST' || r.bookingType.includes('WAITLIST')),
      ).length,
      pending: list.filter((r) => r.status === 'PENDING_PAYMENT').length,
      cancelled: list.filter((r) => r.status === 'CANCELLED').length,
    };
  });

  ngOnInit(): void {
    this.scopeFilter.set(this.auth.isAdmin() ? 'ALL' : 'MINE');
    this.loadAllReservations();
  }

  loadAllReservations(): void {
    this.loading.set(true);
    this.errorMessage.set('');
    this.activeSearchNote.set('');
    this.searchQuery.set('');
    this.confirmingCancelKey.set(null);

    const reg$ = (this.auth.isAdmin()
      ? this.reservationApi.getAllReservations()
      : this.reservationApi.getMyReservations()
    ).pipe(catchError(() => of([] as Reservation[])));

    const tkl$ = (this.auth.isAdmin()
      ? this.tatkalApi.getAllTatkal()
      : this.tatkalApi.getMyTatkal()
    ).pipe(catchError(() => of([] as TatkalReservation[])));

    forkJoin({ regular: reg$, tatkal: tkl$ }).subscribe({
      next: ({ regular, tatkal }) => {
        const merged: DisplayBooking[] = [
          ...regular.map((r) => this.mapRegular(r)),
          ...tatkal.map((t) => this.mapTatkal(t)),
        ].sort((a, b) => b.id - a.id);
        this.bookings.set(merged);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(extractApiError(err).message);
      },
    });
  }

  lookupOnBackend(): void {
    const query = this.searchQuery().trim();
    if (!query) {
      this.loadAllReservations();
      return;
    }

    const upper = query.toUpperCase();
    const isPnrOrId = upper.startsWith('PNR') || upper.startsWith('TKL') || /^\d+$/.test(query);
    if (!isPnrOrId) {
      return;
    }

    this.loading.set(true);
    this.errorMessage.set('');
    this.statusFilter.set('ALL');
    this.confirmingCancelKey.set(null);

    if (upper.startsWith('TKL')) {
      this.tatkalApi.getTatkalByPnr(query).subscribe({
        next: (t) => {
          this.bookings.set([this.mapTatkal(t)]);
          this.activeSearchNote.set(query);
          this.loading.set(false);
        },
        error: (err) => {
          this.loading.set(false);
          this.bookings.set([]);
          this.activeSearchNote.set(query);
          this.errorMessage.set(extractApiError(err).message);
        },
      });
      return;
    }

    const isNumericId = /^\d+$/.test(query);
    const request$ = isNumericId
      ? this.reservationApi.getReservationById(Number(query))
      : this.reservationApi.getReservationByPnr(query);

    request$.subscribe({
      next: (res) => {
        if (!this.auth.isAdmin() && res.pnrNumber) {
          this.reservationApi.trackUserReservation(res.reservationId, res.pnrNumber, this.auth.username());
        }
        this.bookings.set([this.mapRegular(res)]);
        this.activeSearchNote.set(query);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.bookings.set([]);
        this.activeSearchNote.set(query);
        this.errorMessage.set(extractApiError(err).message);
      },
    });
  }

  setFilter(filter: StatusFilter): void {
    this.statusFilter.set(filter);
  }

  setScope(scope: ScopeFilter): void {
    this.scopeFilter.set(scope);
  }

  rowKey(b: DisplayBooking): string {
    return `${b.isTatkalRecord ? 'T' : 'R'}-${b.id}`;
  }

  initiatePayment(b: DisplayBooking): void {
    if (!b.id) return;
    if (b.totalFare && b.totalFare > 0) {
      this.payContext.set({
        reservation: { ...b.rawReservation, reservationId: b.id },
        amount: b.totalFare,
        category: b.isTatkalRecord ? 'TATKAL' : 'REGULAR',
      });
      return;
    }

    this.busyKey.set(this.rowKey(b));
    this.trainApi
      .getTrainByNumber(b.trainNumber)
      .pipe(catchError(() => of(null)))
      .subscribe((train) => {
        this.busyKey.set(null);
        const unitFare = train?.fare ?? 500;
        const amount = unitFare * (b.seatsBooked || 1);
        this.payContext.set({
          reservation: { ...b.rawReservation, reservationId: b.id },
          amount,
          category: b.isTatkalRecord ? 'TATKAL' : 'REGULAR',
        });
      });
  }

  confirmByAdmin(b: DisplayBooking): void {
    if (!b.id || !this.auth.isAdmin() || this.busyKey() !== null) return;
    this.busyKey.set(this.rowKey(b));
    const req$ = b.isTatkalRecord
      ? this.tatkalApi.confirmTatkal(b.id)
      : this.reservationApi.confirmReservation(b.id);
    req$.subscribe({
      next: (msg) => {
        this.busyKey.set(null);
        this.toast.success('Reservation Confirmed', msg);
        this.loadAllReservations();
      },
      error: (err) => {
        this.busyKey.set(null);
        this.toast.error('Confirm Failed', extractApiError(err).message);
      },
    });
  }

  requestCancel(b: DisplayBooking): void {
    this.confirmingCancelKey.set(this.rowKey(b));
  }

  abortCancel(): void {
    this.confirmingCancelKey.set(null);
  }

  cancelTicket(b: DisplayBooking): void {
    if (!b.id || this.busyKey() !== null) return;
    this.busyKey.set(this.rowKey(b));
    this.confirmingCancelKey.set(null);

    const req$ = b.isTatkalRecord
      ? this.tatkalApi.cancelTatkal(b.id)
      : this.reservationApi.cancelReservation(b.id);

    req$.subscribe({
      next: (msg) => {
        this.busyKey.set(null);
        this.toast.success('Reservation Cancelled', msg);
        this.loadAllReservations();
      },
      error: (err) => {
        this.busyKey.set(null);
        this.toast.error('Cancellation Failed', extractApiError(err).message);
      },
    });
  }

  openETicket(b: DisplayBooking): void {
    this.ticketModal.set({
      recordId: b.id,
      pnrNumber: b.pnrNumber,
      trainNumber: b.trainNumber,
      passengerName: b.passengerName,
      seatsBooked: b.seatsBooked,
      status: b.status,
      bookingType: b.bookingType,
      coachClass: b.coachClass,
      coachNumber: b.coachNumber,
      berthNumber: b.berthNumber,
      berthType: b.berthType,
      allocatedBerthsSummary: b.allocatedBerthsSummary,
      boardingStation: b.boardingStation,
      destinationStation: b.destinationStation,
      journeyDate: b.journeyDate,
      baseFare: b.baseFare,
      tatkalSurcharge: b.tatkalSurcharge,
      gstAmount: b.gstAmount,
      convenienceFee: b.convenienceFee,
      totalFare: b.totalFare,
      confirmationProbability: b.confirmationProbability,
      waitlistNumber: b.waitlistNumber,
      passengers: b.passengers,
    });
  }

  closeETicket(): void {
    this.ticketModal.set(null);
  }

  closePaymentModal(): void {
    this.payContext.set(null);
  }

  handlePaid(): void {
    this.loadAllReservations();
  }

  badgeClass(status?: string): string {
    switch ((status || '').toUpperCase()) {
      case 'CONFIRMED':
        return 'badge badge-confirmed';
      case 'RAC':
        return 'badge badge-rac';
      case 'WAITLIST':
        return 'badge badge-waitlist';
      case 'CANCELLED':
        return 'badge badge-cancelled';
      default:
        return 'badge badge-pending';
    }
  }

  private mapRegular(r: Reservation): DisplayBooking {
    return {
      id: r.reservationId ?? 0,
      isTatkalRecord: Boolean(r.isTatkal),
      trainNumber: r.trainNumber,
      passengerName: r.passengerName,
      seatsBooked: r.seatsBooked,
      status: r.status || 'PENDING_PAYMENT',
      pnrNumber: r.pnrNumber || 'N/A',
      coachClass: r.coachClass || 'SL',
      coachNumber: r.coachNumber || '--',
      berthNumber: r.berthNumber || '--',
      berthType: r.berthType || 'STD',
      allocatedBerthsSummary: r.allocatedBerthsSummary || `${r.coachNumber || 'S1'}-${r.berthNumber || '1'}`,
      boardingStation: r.boardingStation || 'Origin',
      destinationStation: r.destinationStation || 'Destination',
      journeyDate: r.journeyDate,
      bookingType: r.bookingType || 'GENERAL',
      waitlistNumber: r.waitlistNumber,
      confirmationProbability: r.confirmationProbability ?? 100,
      baseFare: r.baseFare,
      gstAmount: r.gstAmount,
      convenienceFee: r.convenienceFee,
      totalFare: r.totalFare,
      dynamicMultiplier: r.dynamicMultiplier,
      pricingTier: r.pricingTier,
      pricingNote: r.pricingNote,
      bookedBy: r.bookedBy,
      passengers: r.passengers,
      rawReservation: r,
    };
  }

  private mapTatkal(t: TatkalReservation): DisplayBooking {
    return {
      id: t.tatkalId ?? 0,
      isTatkalRecord: true,
      trainNumber: t.trainNumber,
      passengerName: t.passengerName,
      seatsBooked: t.seatsBooked,
      status: t.status || 'PENDING_PAYMENT',
      pnrNumber: t.pnrNumber || 'N/A',
      coachClass: t.coachClass || 'SL',
      coachNumber: t.coachNumber || '--',
      berthNumber: t.berthNumber || '--',
      berthType: t.berthType || 'STD',
      allocatedBerthsSummary: t.allocatedBerthsSummary || `${t.coachNumber || 'S6'}-${t.berthNumber || '1'}`,
      boardingStation: t.boardingStation || 'Origin',
      destinationStation: t.destinationStation || 'Destination',
      journeyDate: t.journeyDate,
      bookingType: t.bookingType || 'TATKAL',
      waitlistNumber: t.waitlistNumber,
      confirmationProbability: t.confirmationProbability ?? 100,
      baseFare: t.baseFare,
      tatkalSurcharge: t.tatkalSurcharge,
      gstAmount: t.gstAmount,
      convenienceFee: t.convenienceFee,
      totalFare: t.totalFare,
      dynamicMultiplier: t.dynamicMultiplier,
      pricingTier: t.pricingTier,
      pricingNote: t.pricingNote,
      bookedBy: t.bookedBy,
      passengers: t.passengers,
      rawReservation: {
        reservationId: t.tatkalId,
        trainNumber: t.trainNumber,
        passengerName: t.passengerName,
        seatsBooked: t.seatsBooked,
        status: t.status,
        pnrNumber: t.pnrNumber,
        bookedBy: t.bookedBy,
      },
    };
  }
}
