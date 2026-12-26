import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';
import { ToastService } from '../../../core/services/toast.service';
import { extractApiError } from '../../../core/utils/error-message.util';
import { Reservation } from '../../../models/reservation.model';
import { MessagingStatus, RailwayEvent, Train } from '../../../models/train.model';
import { User } from '../../../models/user.model';
import { AuthApiService } from '../../../services/auth-api.service';
import { ReservationApiService } from '../../../services/reservation-api.service';
import { TrainApiService } from '../../../services/train-api.service';
import { UserApiService } from '../../../services/user-api.service';

@Component({
  selector: 'app-admin-dashboard',
  imports: [RouterLink, CurrencyPipe, DatePipe],
  templateUrl: './admin-dashboard.component.html',
  styleUrl: './admin-dashboard.component.css',
})
export class AdminDashboardComponent implements OnInit {
  private readonly trainApi = inject(TrainApiService);
  private readonly reservationApi = inject(ReservationApiService);
  private readonly userApi = inject(UserApiService);
  private readonly toast = inject(ToastService);
  readonly auth = inject(AuthApiService);

  readonly trains = signal<Train[]>([]);
  readonly reservations = signal<Reservation[]>([]);
  readonly users = signal<User[]>([]);
  readonly messagingStatus = signal<MessagingStatus | null>(null);
  readonly loading = signal(true);
  readonly refreshingEvents = signal(false);
  readonly confirmingId = signal<number | null>(null);

  readonly recentEvents = computed<RailwayEvent[]>(() =>
    (this.messagingStatus()?.recentEvents ?? []).slice(0, 12),
  );
  readonly activeVelocities = computed<Array<{ trainNumber: string; count: number }>>(() => {
    const map = this.messagingStatus()?.activeTrainVelocities ?? {};
    return Object.entries(map).map(([trainNumber, count]) => ({ trainNumber, count }));
  });

  readonly totalSeats = computed(() =>
    this.trains().reduce((sum, t) => sum + (t.totalSeats || 0), 0),
  );
  readonly availableSeats = computed(() =>
    this.trains().reduce((sum, t) => sum + (t.availableSeats || 0), 0),
  );
  readonly confirmedCount = computed(
    () => this.reservations().filter((r) => r.status === 'CONFIRMED').length,
  );
  readonly pendingReservations = computed(() =>
    this.reservations()
      .filter((r) => r.status === 'PENDING_PAYMENT')
      .slice(0, 6),
  );
  readonly pendingCount = computed(
    () => this.reservations().filter((r) => r.status === 'PENDING_PAYMENT').length,
  );
  readonly adminUserCount = computed(
    () => this.users().filter((u) => (u.role || '').toUpperCase().includes('ADMIN')).length,
  );
  readonly lowSeatTrains = computed(() =>
    this.trains()
      .filter((t) => t.totalSeats > 0 && t.availableSeats / t.totalSeats <= 0.25)
      .slice(0, 5),
  );

  ngOnInit(): void {
    this.loadOverview();
  }

  loadOverview(): void {
    this.loading.set(true);

    forkJoin({
      trains: this.trainApi.getAllTrains().pipe(catchError(() => of([] as Train[]))),
      reservations: this.reservationApi
        .getAllReservations()
        .pipe(catchError(() => of([] as Reservation[]))),
      users: this.userApi.getAllUsers().pipe(catchError(() => of([] as User[]))),
      messaging: this.trainApi.getMessagingStatus().pipe(catchError(() => of(null))),
    }).subscribe({
      next: ({ trains, reservations, users, messaging }) => {
        this.trains.set(trains);
        this.reservations.set([...reservations].reverse());
        this.users.set(users);
        this.messagingStatus.set(messaging);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
      },
    });
  }

  refreshMessaging(): void {
    if (this.refreshingEvents()) return;
    this.refreshingEvents.set(true);
    this.trainApi
      .getMessagingStatus()
      .pipe(catchError(() => of(null)))
      .subscribe((status) => {
        this.messagingStatus.set(status);
        this.refreshingEvents.set(false);
      });
  }

  eventBadgeClass(eventType: string): string {
    const t = (eventType || '').toUpperCase();
    if (t.includes('CONFIRMED') || t.includes('SUCCEEDED') || t.includes('UPGRADED')) {
      return 'badge badge-confirmed';
    }
    if (t.includes('CANCELLED') || t.includes('REFUND')) {
      return 'badge badge-cancelled';
    }
    if (t.includes('CREATED') || t.includes('ORDER')) {
      return 'badge badge-pending';
    }
    return 'badge badge-user';
  }

  confirmPending(res: Reservation): void {
    if (!res.reservationId || this.confirmingId() !== null) {
      return;
    }
    this.confirmingId.set(res.reservationId);
    this.reservationApi.confirmReservation(res.reservationId).subscribe({
      next: (msg) => {
        this.confirmingId.set(null);
        this.toast.success('Confirmed', msg);
        this.loadOverview();
      },
      error: (err) => {
        this.confirmingId.set(null);
        this.toast.error('Confirm Failed', extractApiError(err).message);
      },
    });
  }
}
