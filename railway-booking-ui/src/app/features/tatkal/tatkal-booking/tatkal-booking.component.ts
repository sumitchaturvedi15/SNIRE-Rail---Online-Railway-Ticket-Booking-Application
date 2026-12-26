import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { FormArray, FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { catchError, of } from 'rxjs';
import { ToastService } from '../../../core/services/toast.service';
import { extractApiError } from '../../../core/utils/error-message.util';
import {
  differentStationsValidator,
  offsetLocalDate,
  personNameValidator,
} from '../../../core/utils/validators.util';
import {
  CoachClass,
  Reservation,
  TatkalReservation,
  TatkalWindowStatus,
} from '../../../models/reservation.model';
import { DynamicFareQuote, Train } from '../../../models/train.model';
import { SavedPassenger, User } from '../../../models/user.model';
import { AuthApiService } from '../../../services/auth-api.service';
import { TatkalApiService } from '../../../services/tatkal-api.service';
import { TrainApiService } from '../../../services/train-api.service';
import { UserApiService } from '../../../services/user-api.service';
import { EticketComponent, UnifiedTicketView } from '../../../shared/components/eticket/eticket.component';
import { PaymentModalComponent } from '../../../shared/components/payment-modal/payment-modal.component';

@Component({
  selector: 'app-tatkal-booking',
  imports: [ReactiveFormsModule, CurrencyPipe, DatePipe, PaymentModalComponent, EticketComponent],
  templateUrl: './tatkal-booking.component.html',
  styleUrl: './tatkal-booking.component.css',
})
export class TatkalBookingComponent implements OnInit, OnDestroy {
  private readonly fb = inject(FormBuilder);
  private readonly tatkalApi = inject(TatkalApiService);
  private readonly trainApi = inject(TrainApiService);
  private readonly userApi = inject(UserApiService);
  private readonly toast = inject(ToastService);
  private readonly route = inject(ActivatedRoute);
  readonly auth = inject(AuthApiService);

  private timerHandle?: ReturnType<typeof setInterval>;

  readonly step = signal<'search' | 'book' | 'success'>('search');
  readonly fleetTrains = signal<Train[]>([]);
  readonly savedPassengers = signal<SavedPassenger[]>([]);
  readonly userProfile = signal<User | null>(null);
  readonly myTatkalList = signal<TatkalReservation[]>([]);
  readonly selectedTrain = signal<Train | null>(null);
  readonly windowStatus = signal<TatkalWindowStatus | null>(null);
  readonly createdReservation = signal<TatkalReservation | null>(null);
  readonly payContext = signal<{ reservation: Reservation; amount: number } | null>(null);
  readonly eTicketView = signal<UnifiedTicketView | null>(null);

  readonly searchLoading = signal(false);
  readonly bookLoading = signal(false);
  readonly demoBypass = signal(false);
  readonly errorMessage = signal('');
  readonly acCountdown = signal('--:--:--');
  readonly slCountdown = signal('--:--:--');
  readonly selectedClass = signal<CoachClass>('SL');
  readonly passengerCount = signal(1);
  readonly liveQuote = signal<DynamicFareQuote | null>(null);
  private initialQueryFrom = '';
  private initialQueryTo = '';
  private initialQueryDate = '';

  readonly COACH_CLASSES = [
    { value: 'SL' as CoachClass, label: 'Sleeper (SL)', mult: 1.0 },
    { value: '3A' as CoachClass, label: '3rd AC (3A)', mult: 2.1 },
    { value: '2A' as CoachClass, label: '2nd AC (2A)', mult: 3.4 },
    { value: '1A' as CoachClass, label: '1st AC (1A)', mult: 5.5 },
    { value: 'CC' as CoachClass, label: 'Chair Car (CC)', mult: 1.5 },
  ];

  readonly searchForm = this.fb.nonNullable.group({
    trainNumber: ['', [Validators.required]],
  });

  readonly bookForm = this.fb.nonNullable.group(
    {
      coachClass: ['SL' as CoachClass, [Validators.required]],
      boardingStation: ['', [Validators.required, Validators.minLength(2)]],
      destinationStation: ['', [Validators.required, Validators.minLength(2)]],
      journeyDate: ['', [Validators.required]],
      passengers: this.fb.array<FormGroup>([]),
    },
    { validators: differentStationsValidator('boardingStation', 'destinationStation') },
  );

  get passengersArray(): FormArray<FormGroup> {
    return this.bookForm.controls.passengers;
  }

  get berthOptions(): Array<{ value: string; label: string }> {
    const cls = this.selectedClass();
    if (cls === 'CC') {
      return [
        { value: 'WINDOW', label: 'Window (W)' },
        { value: 'AISLE', label: 'Aisle (A)' },
      ];
    }
    if (cls === '1A') {
      return [
        { value: 'LOWER', label: 'Lower (LB)' },
        { value: 'UPPER', label: 'Upper (UB)' },
      ];
    }
    if (cls === '2A') {
      return [
        { value: 'LOWER', label: 'Lower (LB)' },
        { value: 'UPPER', label: 'Upper (UB)' },
        { value: 'SIDE_LOWER', label: 'Side Lower (SL)' },
        { value: 'SIDE_UPPER', label: 'Side Upper (SU)' },
      ];
    }
    return [
      { value: 'LOWER', label: 'Lower (LB)' },
      { value: 'MIDDLE', label: 'Middle (MB)' },
      { value: 'UPPER', label: 'Upper (UB)' },
      { value: 'SIDE_LOWER', label: 'Side Lower (SL)' },
      { value: 'SIDE_UPPER', label: 'Side Upper (SU)' },
    ];
  }

  readonly availableClasses = computed(() => {
    const raw = this.selectedTrain()?.availableClasses;
    const allowed = raw
      ? raw.split(',').map((c) => c.trim().toUpperCase())
      : ['SL', '3A', '2A', '1A', 'CC'];
    const filtered = this.COACH_CLASSES.filter((c) => allowed.includes(c.value));
    return filtered.length > 0 ? filtered : this.COACH_CLASSES;
  });

  readonly routeStops = computed(() => {
    const t = this.selectedTrain();
    if (!t) return [];
    const stops: string[] = [];
    if (t.source) stops.push(t.source);
    if (t.intermediateStations) {
      t.intermediateStations.split(',').forEach((s) => {
        if (s.trim()) stops.push(s.trim());
      });
    }
    if (t.destination) stops.push(t.destination);
    return stops;
  });

  readonly fareSummary = computed(() => {
    const train = this.selectedTrain();
    if (!train) return { baseFare: 0, surcharge: 0, gst: 0, convenience: 0, total: 0, dynamicMultiplier: 1.0, pricingReason: '' };
    const cls = this.selectedClass();
    const mult = this.COACH_CLASSES.find((c) => c.value === cls)?.mult ?? 1.0;
    const seats = this.passengerCount();
    const q = this.liveQuote();
    const unitFare =
      q && q.coachClass === cls && q.classUnitFare > 0
        ? q.classUnitFare
        : Math.round((train.dynamicFare ?? train.fare) * mult);
    const baseFare = unitFare * seats;

    let surchargePerSeat = q && q.coachClass === cls && q.tatkalSurchargePerSeat > 0 ? q.tatkalSurchargePerSeat : 100;
    if (!q || q.coachClass !== cls || q.tatkalSurchargePerSeat <= 0) {
      if (cls === 'SL') surchargePerSeat = Math.min(200, Math.max(100, Math.round(unitFare * 0.3)));
      else if (cls === 'CC') surchargePerSeat = Math.min(225, Math.max(125, Math.round(unitFare * 0.3)));
      else if (cls === '3A') surchargePerSeat = Math.min(400, Math.max(300, Math.round(unitFare * 0.3)));
      else surchargePerSeat = Math.min(500, Math.max(400, Math.round(unitFare * 0.3)));
    }

    const surcharge = surchargePerSeat * seats;
    const gst = cls === 'SL' ? 0 : Math.round((baseFare + surcharge) * 0.05);
    const convenience = cls === 'SL' ? 15 : 30;
    return {
      baseFare,
      surcharge,
      gst,
      convenience,
      total: baseFare + surcharge + gst + convenience,
      dynamicMultiplier: q?.dynamicMultiplier ?? train.dynamicMultiplier ?? 1.0,
      pricingReason: q?.pricingReason ?? train.pricingReason ?? '',
    };
  });

  get minJourneyDate(): string {
    return offsetLocalDate(0);
  }

  get maxJourneyDate(): string {
    return offsetLocalDate(2);
  }

  ngOnInit(): void {
    this.startCountdowns();
    this.loadMetadataAndHistory();

    this.route.queryParamMap.subscribe((params) => {
      const trainNum = params.get('train');
      this.initialQueryFrom = params.get('from') || '';
      this.initialQueryTo = params.get('to') || '';
      this.initialQueryDate = params.get('date') || '';
      if (trainNum) {
        this.searchForm.patchValue({ trainNumber: trainNum });
        this.selectTrainByNumber(trainNum);
      }
    });

    this.bookForm.controls.coachClass.valueChanges.subscribe((cls) => {
      this.selectedClass.set(cls);
      const allowed = new Set(this.berthOptions.map((b) => b.value));
      const fallback = cls === 'CC' ? 'WINDOW' : 'LOWER';
      for (const ctrl of this.passengersArray.controls) {
        const cur = String(ctrl.get('berthPreference')?.value || '');
        if (!allowed.has(cur)) {
          ctrl.patchValue({ berthPreference: fallback });
        }
      }
      this.refreshWindowStatus();
      this.fetchDynamicQuote();
    });

    this.bookForm.controls.journeyDate.valueChanges.subscribe(() => {
      this.refreshWindowStatus();
      this.fetchDynamicQuote();
    });

    this.bookForm.controls.boardingStation.valueChanges.subscribe(() => {
      this.fetchDynamicQuote();
    });

    this.bookForm.controls.destinationStation.valueChanges.subscribe(() => {
      this.fetchDynamicQuote();
    });
  }

  ngOnDestroy(): void {
    if (this.timerHandle) clearInterval(this.timerHandle);
  }

  loadMetadataAndHistory(): void {
    this.trainApi
      .getAllTrains()
      .pipe(catchError(() => of([] as Train[])))
      .subscribe((list) => this.fleetTrains.set(list));

    this.userApi
      .getSavedPassengers()
      .pipe(catchError(() => of([] as SavedPassenger[])))
      .subscribe((list) => this.savedPassengers.set(list));

    this.userApi
      .getProfile()
      .pipe(catchError(() => of(null as User | null)))
      .subscribe((u) => this.userProfile.set(u));

    this.loadMyTatkalBookings();
  }

  loadMyTatkalBookings(): void {
    const req$ = this.auth.isAdmin() ? this.tatkalApi.getAllTatkal() : this.tatkalApi.getMyTatkal();
    req$.pipe(catchError(() => of([] as TatkalReservation[]))).subscribe((list) => {
      this.myTatkalList.set([...list].sort((a, b) => (b.tatkalId ?? 0) - (a.tatkalId ?? 0)));
    });
  }

  searchTrain(): void {
    if (this.searchForm.invalid) {
      this.searchForm.markAllAsTouched();
      return;
    }
    this.selectTrainByNumber(this.searchForm.controls.trainNumber.value.trim());
  }

  selectTrainByNumber(trainNumber: string): void {
    this.searchLoading.set(true);
    this.errorMessage.set('');
    this.trainApi.getTrainByNumber(trainNumber).subscribe({
      next: (train) => {
        this.selectedTrain.set(train);
        const firstClass = (train.availableClasses?.split(',')[0]?.trim() as CoachClass) || 'SL';
        this.selectedClass.set(firstClass);
        const defaultDate =
          this.initialQueryDate &&
          this.initialQueryDate >= this.minJourneyDate &&
          this.initialQueryDate <= this.maxJourneyDate
            ? this.initialQueryDate
            : offsetLocalDate(1);
        this.bookForm.patchValue({
          coachClass: firstClass,
          boardingStation: this.initialQueryFrom || train.source || '',
          destinationStation: this.initialQueryTo || train.destination || '',
          journeyDate: defaultDate,
        });
        this.passengersArray.clear();
        const profile = this.userProfile();
        const fullName = profile
          ? [profile.firstName, profile.lastName].filter(Boolean).join(' ').trim()
          : '';
        this.addPassenger({
          passengerName: fullName,
          age: this.ageFromDob(profile?.dob) ?? 28,
          gender: profile?.gender || 'M',
          berthPreference: firstClass === 'CC' ? 'WINDOW' : 'LOWER',
        });
        this.step.set('book');
        this.searchLoading.set(false);
        this.refreshWindowStatus();
        this.fetchDynamicQuote();
      },
      error: (err) => {
        this.searchLoading.set(false);
        this.errorMessage.set(extractApiError(err).message);
      },
    });
  }

  refreshWindowStatus(): void {
    const t = this.selectedTrain();
    const dt = this.bookForm.controls.journeyDate.value;
    const cls = this.selectedClass();
    if (!t || !dt) return;

    this.tatkalApi
      .getWindowStatus(t.trainNumber, dt, cls)
      .pipe(catchError(() => of(null)))
      .subscribe((ws) => this.windowStatus.set(ws));
  }

  fetchDynamicQuote(): void {
    const t = this.selectedTrain();
    const raw = this.bookForm.getRawValue();
    const board = raw.boardingStation.trim();
    const dest = raw.destinationStation.trim();
    if (!t || !board || !dest || board.toLowerCase() === dest.toLowerCase()) return;

    this.trainApi
      .getFareQuote(t.trainNumber, board, dest, raw.coachClass, raw.journeyDate || undefined, true)
      .pipe(catchError(() => of(null)))
      .subscribe((q) => {
        if (q) this.liveQuote.set(q);
      });
  }

  addPassenger(prefill?: Partial<SavedPassenger>): void {
    if (this.passengersArray.length >= 4) {
      this.toast.warning('Tatkal Limit', 'Maximum 4 passengers allowed per Tatkal PNR.');
      return;
    }
    const cls = this.selectedClass();
    const ageVal = prefill?.age ?? 28;
    const allowed = new Set(this.berthOptions.map((b) => b.value));
    const rawPref = prefill?.berthPreference || (cls === 'CC' ? 'WINDOW' : 'LOWER');
    const pref =
      cls === 'CC'
        ? 'WINDOW'
        : ageVal >= 60
          ? 'LOWER'
          : allowed.has(rawPref)
            ? rawPref
            : 'LOWER';

    const group = this.fb.nonNullable.group({
      passengerName: [prefill?.passengerName || '', [Validators.required, personNameValidator(2, 50)]],
      age: [ageVal, [Validators.required, Validators.min(1), Validators.max(120)]],
      gender: [prefill?.gender || 'M', [Validators.required]],
      berthPreference: [pref],
    });

    group.controls.age.valueChanges.subscribe((age) => {
      if (Number(age) >= 60 && this.selectedClass() !== 'CC') {
        group.controls.berthPreference.setValue('LOWER');
      }
    });

    this.passengersArray.push(group);
    this.passengerCount.set(this.passengersArray.length);
  }

  removePassenger(idx: number): void {
    if (this.passengersArray.length <= 1) return;
    this.passengersArray.removeAt(idx);
    this.passengerCount.set(this.passengersArray.length);
  }

  applySavedPassenger(sp: SavedPassenger): void {
    const first = this.passengersArray.at(0);
    const firstName = String(first?.get('passengerName')?.value || '').trim();
    const isEmpty = this.passengersArray.length === 1 && !firstName;
    const cls = this.selectedClass();
    const pref =
      cls === 'CC' ? 'WINDOW' : sp.age >= 60 ? 'LOWER' : sp.berthPreference || 'LOWER';

    if (isEmpty) {
      first.patchValue({
        passengerName: sp.passengerName,
        age: sp.age,
        gender: sp.gender,
        berthPreference: pref,
      });
      return;
    }
    this.addPassenger({ ...sp, berthPreference: pref });
  }

  toggleDemoBypass(): void {
    this.demoBypass.update((v) => !v);
  }

  bookTatkal(): void {
    if (this.bookForm.invalid || this.bookLoading() || !this.selectedTrain()) {
      this.bookForm.markAllAsTouched();
      this.errorMessage.set('Please fix the highlighted fields before continuing.');
      return;
    }
    const raw = this.bookForm.getRawValue();
    const passengers = raw.passengers.map((p) => ({
      passengerName: String(p['passengerName']).trim().replace(/\s+/g, ' '),
      age: Number(p['age']),
      gender: String(p['gender']),
      berthPreference: String(p['berthPreference']),
    }));

    this.bookLoading.set(true);
    this.errorMessage.set('');

    this.tatkalApi
      .bookTatkal({
        trainNumber: this.selectedTrain()!.trainNumber,
        passengerName: passengers[0].passengerName,
        passengerAge: passengers[0].age,
        passengerGender: passengers[0].gender,
        seatsBooked: passengers.length,
        coachClass: raw.coachClass,
        berthPreference: passengers[0].berthPreference,
        boardingStation: raw.boardingStation.trim(),
        destinationStation: raw.destinationStation.trim(),
        journeyDate: raw.journeyDate,
        demoBypassWindow: this.demoBypass(),
        passengers,
      })
      .subscribe({
        next: (res) => {
          this.bookLoading.set(false);
          this.createdReservation.set(res);
          this.step.set('success');
          this.loadMyTatkalBookings();
          this.toast.success('Tatkal Ticket Reserved', `PNR: ${res.pnrNumber}`);
        },
        error: (err) => {
          this.bookLoading.set(false);
          this.errorMessage.set(extractApiError(err).message);
        },
      });
  }

  openPaymentFor(res: TatkalReservation): void {
    if (!res.tatkalId) return;
    this.payContext.set({
      reservation: {
        reservationId: res.tatkalId,
        trainNumber: res.trainNumber,
        passengerName: res.passengerName,
        seatsBooked: res.seatsBooked,
        pnrNumber: res.pnrNumber,
        status: res.status,
      },
      amount: res.totalFare ?? this.fareSummary().total,
    });
  }

  cancelTatkalBooking(res: TatkalReservation): void {
    if (!res.tatkalId) return;
    this.tatkalApi.cancelTatkal(res.tatkalId).subscribe({
      next: (msg) => {
        this.toast.success('Tatkal Cancelled', msg);
        this.loadMyTatkalBookings();
        this.loadMetadataAndHistory();
      },
      error: (err) => this.toast.error('Cancel Failed', extractApiError(err).message),
    });
  }

  openETicket(res: TatkalReservation): void {
    this.eTicketView.set({
      recordId: res.tatkalId,
      pnrNumber: res.pnrNumber,
      trainNumber: res.trainNumber,
      passengerName: res.passengerName,
      seatsBooked: res.seatsBooked,
      status: res.status,
      bookingType: res.bookingType,
      coachClass: res.coachClass,
      coachNumber: res.coachNumber,
      berthNumber: res.berthNumber,
      berthType: res.berthType,
      allocatedBerthsSummary: res.allocatedBerthsSummary,
      boardingStation: res.boardingStation,
      destinationStation: res.destinationStation,
      journeyDate: res.journeyDate,
      baseFare: res.baseFare,
      tatkalSurcharge: res.tatkalSurcharge,
      gstAmount: res.gstAmount,
      convenienceFee: res.convenienceFee,
      totalFare: res.totalFare,
      confirmationProbability: res.confirmationProbability,
      waitlistNumber: res.waitlistNumber,
      passengers: res.passengers,
    });
  }

  onPaid(): void {
    this.loadMyTatkalBookings();
    const created = this.createdReservation();
    if (created?.tatkalId) {
      this.tatkalApi.getTatkalById(created.tatkalId).subscribe((fresh) => this.createdReservation.set(fresh));
    }
  }

  reset(): void {
    this.step.set('search');
    this.selectedTrain.set(null);
    this.createdReservation.set(null);
    this.windowStatus.set(null);
    this.errorMessage.set('');
  }

  private ageFromDob(dob?: string): number | null {
    if (!dob) return null;
    const d = new Date(`${dob}T00:00:00`);
    if (Number.isNaN(d.getTime())) return null;
    const now = new Date();
    let age = now.getFullYear() - d.getFullYear();
    const m = now.getMonth() - d.getMonth();
    if (m < 0 || (m === 0 && now.getDate() < d.getDate())) age--;
    return age >= 1 && age <= 120 ? age : null;
  }

  private startCountdowns(): void {
    const update = () => {
      this.acCountdown.set(this.computeTimerToHour(10));
      this.slCountdown.set(this.computeTimerToHour(11));
    };
    update();
    this.timerHandle = setInterval(update, 1000);
  }

  private computeTimerToHour(targetHour: number): string {
    const now = new Date();
    const next = new Date(now);
    if (now.getHours() >= targetHour) {
      next.setDate(next.getDate() + 1);
    }
    next.setHours(targetHour, 0, 0, 0);
    const diff = next.getTime() - now.getTime();
    const h = Math.floor(diff / 3600000);
    const m = Math.floor((diff % 3600000) / 60000);
    const s = Math.floor((diff % 60000) / 1000);
    return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
  }
}
