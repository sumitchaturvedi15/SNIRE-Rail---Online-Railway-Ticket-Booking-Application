import { CurrencyPipe } from '@angular/common';
import { Component, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { FormArray, FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { catchError, of } from 'rxjs';
import { ToastService } from '../../../core/services/toast.service';
import { extractApiError } from '../../../core/utils/error-message.util';
import {
  differentStationsValidator,
  offsetLocalDate,
  personNameValidator,
} from '../../../core/utils/validators.util';
import { BerthSlot, CoachClass, Reservation } from '../../../models/reservation.model';
import { DynamicFareQuote, Train } from '../../../models/train.model';
import { SavedPassenger, User } from '../../../models/user.model';
import { AuthApiService } from '../../../services/auth-api.service';
import { ReservationApiService } from '../../../services/reservation-api.service';
import { TrainApiService } from '../../../services/train-api.service';
import { UserApiService } from '../../../services/user-api.service';
import { SeatMapComponent } from '../seat-map/seat-map.component';

interface ClassOption {
  value: CoachClass;
  label: string;
  multiplier: number;
  desc: string;
}

interface BerthOption {
  value: string;
  label: string;
}

@Component({
  selector: 'app-booking-modal',
  imports: [ReactiveFormsModule, CurrencyPipe, SeatMapComponent],
  templateUrl: './booking-modal.component.html',
  styleUrl: './booking-modal.component.css',
})
export class BookingModalComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthApiService);
  private readonly reservationApi = inject(ReservationApiService);
  private readonly trainApi = inject(TrainApiService);
  private readonly userApi = inject(UserApiService);
  private readonly toast = inject(ToastService);

  readonly train = input.required<Train>();
  readonly initialBoarding = input<string>('');
  readonly initialDestination = input<string>('');
  readonly initialJourneyDate = input<string>('');
  readonly closed = output<void>();
  readonly booked = output<Reservation>();
  readonly payNow = output<{ reservation: Reservation; amount: number }>();

  readonly submitting = signal(false);
  readonly errorMessage = signal('');
  readonly createdReservation = signal<Reservation | null>(null);
  readonly savedPassengers = signal<SavedPassenger[]>([]);
  readonly showSeatMap = signal(false);
  readonly selectedCoachClass = signal<CoachClass>('SL');
  readonly selectedJourneyDate = signal('');
  readonly passengerCount = signal(1);
  readonly liveQuote = signal<DynamicFareQuote | null>(null);
  readonly infoNote = signal('Lower berths are automatically prioritized for senior citizens (age 60+).');

  readonly COACH_CLASSES: ClassOption[] = [
    { value: 'SL', label: 'Sleeper (SL)', multiplier: 1.0, desc: '72 berths/coach' },
    { value: '3A', label: '3rd AC (3A)', multiplier: 2.1, desc: '64 berths/coach' },
    { value: '2A', label: '2nd AC (2A)', multiplier: 3.4, desc: '48 berths/coach' },
    { value: '1A', label: '1st AC (1A)', multiplier: 5.5, desc: '24 berths/coach' },
    { value: 'CC', label: 'Chair Car (CC)', multiplier: 1.5, desc: '78 seats/coach' },
  ];

  readonly bookingForm = this.fb.nonNullable.group(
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
    return this.bookingForm.controls.passengers;
  }

  readonly routeStops = computed(() => {
    const t = this.train();
    if (t.routeStops && t.routeStops.length > 0) return t.routeStops;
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

  readonly availableClasses = computed(() => {
    const raw = this.train().availableClasses;
    const allowed = raw
      ? raw.split(',').map((c) => c.trim().toUpperCase())
      : ['SL', '3A', '2A', '1A', 'CC'];
    const filtered = this.COACH_CLASSES.filter((c) => allowed.includes(c.value));
    return filtered.length > 0 ? filtered : this.COACH_CLASSES;
  });

  readonly dynamicSlFare = computed(() => {
    const q = this.liveQuote();
    if (q && q.dynamicSlUnitFare > 0) return q.dynamicSlUnitFare;
    return this.train().dynamicFare ?? this.train().fare;
  });

  readonly fareBreakdown = computed(() => {
    const cls = this.selectedCoachClass();
    const count = this.passengerCount();
    const q = this.liveQuote();
    const mult = this.COACH_CLASSES.find((c) => c.value === cls)?.multiplier ?? 1.0;

    const unitClassFare =
      q && q.coachClass === cls && q.classUnitFare > 0
        ? q.classUnitFare
        : Math.round(this.dynamicSlFare() * mult);
    const baseFare = Math.round(unitClassFare * count);
    const gstAmount = cls === 'SL' ? 0 : Math.round(baseFare * 0.05);
    const convenienceFee = cls === 'SL' ? 15 : 30;
    return {
      baseFare,
      gstAmount,
      convenienceFee,
      totalFare: baseFare + gstAmount + convenienceFee,
      pricingReason: q?.pricingReason || this.train().pricingReason || '',
      dynamicMultiplier: q?.dynamicMultiplier ?? this.train().dynamicMultiplier ?? 1.0,
      segmentDistanceKm: q?.segmentDistanceKm ?? this.train().segmentDistanceKm ?? this.train().distanceKm,
    };
  });

  get berthOptions(): BerthOption[] {
    const cls = this.selectedCoachClass();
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

  get minJourneyDate(): string {
    return offsetLocalDate(0);
  }

  get maxJourneyDate(): string {
    return offsetLocalDate(120);
  }

  ngOnInit(): void {
    const t = this.train();
    const defaultClass = this.availableClasses()[0]?.value || 'SL';
    const defaultDate = this.initialJourneyDate() || offsetLocalDate(1);
    const defaultBoarding = this.initialBoarding() || t.matchedSource || t.source || '';
    const defaultDest = this.initialDestination() || t.matchedDestination || t.destination || '';

    this.selectedCoachClass.set(defaultClass);
    this.selectedJourneyDate.set(defaultDate);

    this.bookingForm.patchValue({
      coachClass: defaultClass,
      boardingStation: defaultBoarding,
      destinationStation: defaultDest,
      journeyDate: defaultDate,
    });

    this.addPassenger({
      passengerName: '',
      age: 28,
      gender: 'M',
      berthPreference: defaultClass === 'CC' ? 'WINDOW' : 'LOWER',
    });

    this.userApi
      .getProfile()
      .pipe(catchError(() => of(null as User | null)))
      .subscribe((profile) => {
        if (!profile) return;
        const first = this.passengersArray.at(0);
        if (!first || String(first.get('passengerName')?.value || '').trim()) return;
        const fullName = [profile.firstName, profile.lastName].filter(Boolean).join(' ').trim();
        if (fullName) {
          first.patchValue({
            passengerName: fullName,
            age: this.ageFromDob(profile.dob) ?? 28,
            gender: profile.gender || 'M',
          });
        }
      });

    this.bookingForm.controls.coachClass.valueChanges.subscribe((cls) => {
      this.selectedCoachClass.set(cls);
      const allowed = new Set(this.berthOptions.map((b) => b.value));
      const fallbackPref = cls === 'CC' ? 'WINDOW' : 'LOWER';
      for (const ctrl of this.passengersArray.controls) {
        const cur = String(ctrl.get('berthPreference')?.value || '');
        if (!allowed.has(cur)) {
          ctrl.patchValue({ berthPreference: fallbackPref });
        }
      }
      this.refreshAdvice();
      this.fetchDynamicQuote();
    });

    this.bookingForm.controls.journeyDate.valueChanges.subscribe((dt) => {
      if (dt) {
        this.selectedJourneyDate.set(dt);
        this.fetchDynamicQuote();
      }
    });

    this.bookingForm.controls.boardingStation.valueChanges.subscribe(() => {
      this.fetchDynamicQuote();
    });

    this.bookingForm.controls.destinationStation.valueChanges.subscribe(() => {
      this.fetchDynamicQuote();
    });

    this.userApi
      .getSavedPassengers()
      .pipe(catchError(() => of([] as SavedPassenger[])))
      .subscribe((list) => this.savedPassengers.set(list));

    this.fetchDynamicQuote();
  }

  fetchDynamicQuote(): void {
    const t = this.train();
    const raw = this.bookingForm.getRawValue();
    const board = raw.boardingStation.trim();
    const dest = raw.destinationStation.trim();
    if (!board || !dest || board.toLowerCase() === dest.toLowerCase()) {
      return;
    }

    this.trainApi
      .getFareQuote(t.trainNumber, board, dest, raw.coachClass, raw.journeyDate || undefined, false)
      .pipe(catchError(() => of(null)))
      .subscribe((quote) => {
        if (quote) {
          this.liveQuote.set(quote);
        }
      });
  }

  addPassenger(prefill?: Partial<SavedPassenger>): void {
    if (this.passengersArray.length >= 6) {
      this.toast.warning('Maximum Limit', 'Up to 6 passengers allowed per booking.');
      return;
    }

    const defaultPref = this.selectedCoachClass() === 'CC' ? 'WINDOW' : 'LOWER';
    const ageVal = prefill?.age ?? 28;
    const prefVal =
      ageVal >= 60 && this.selectedCoachClass() !== 'CC'
        ? 'LOWER'
        : prefill?.berthPreference || defaultPref;

    const group = this.fb.nonNullable.group({
      passengerName: [prefill?.passengerName || '', [Validators.required, personNameValidator(2, 50)]],
      age: [ageVal, [Validators.required, Validators.min(1), Validators.max(120)]],
      gender: [prefill?.gender || 'M', [Validators.required]],
      berthPreference: [prefVal],
    });

    group.controls.age.valueChanges.subscribe((age) => {
      if (Number(age) >= 60 && this.selectedCoachClass() !== 'CC') {
        group.controls.berthPreference.setValue('LOWER');
      }
      this.refreshAdvice();
    });

    this.passengersArray.push(group);
    this.passengerCount.set(this.passengersArray.length);
    this.refreshAdvice();
  }

  removePassenger(index: number): void {
    if (this.passengersArray.length <= 1) return;
    this.passengersArray.removeAt(index);
    this.passengerCount.set(this.passengersArray.length);
    this.refreshAdvice();
  }

  applySavedPassenger(sp: SavedPassenger): void {
    const first = this.passengersArray.at(0);
    const firstName = String(first?.get('passengerName')?.value || '').trim();
    const isEmptySingle = this.passengersArray.length === 1 && !firstName;

    const pref =
      this.selectedCoachClass() === 'CC'
        ? 'WINDOW'
        : sp.age >= 60
          ? 'LOWER'
          : sp.berthPreference && sp.berthPreference !== 'NO_PREF'
            ? sp.berthPreference
            : 'LOWER';

    if (isEmptySingle) {
      first.patchValue({
        passengerName: sp.passengerName,
        age: sp.age,
        gender: sp.gender,
        berthPreference: pref,
      });
      this.refreshAdvice();
      return;
    }

    this.addPassenger({ ...sp, berthPreference: pref });
  }

  selectClass(cls: CoachClass): void {
    this.bookingForm.controls.coachClass.setValue(cls);
  }

  toggleSeatMap(): void {
    this.showSeatMap.update((v) => !v);
  }

  onBerthPickedFromMap(slot: BerthSlot): void {
    const first = this.passengersArray.at(0);
    if (first) {
      first.patchValue({ berthPreference: slot.berthType });
      this.toast.info(
        'Preference Updated',
        `Selected ${slot.coachNumber}-${slot.berthNumber} (${slot.berthType}).`,
      );
    }
  }

  submitBooking(): void {
    if (this.bookingForm.invalid || this.submitting()) {
      this.bookingForm.markAllAsTouched();
      this.errorMessage.set('Please fix the highlighted fields before continuing.');
      return;
    }

    const t = this.train();
    const raw = this.bookingForm.getRawValue();
    const passengers = raw.passengers.map((p) => ({
      passengerName: String(p['passengerName']).trim().replace(/\s+/g, ' '),
      age: Number(p['age']),
      gender: String(p['gender']),
      berthPreference: String(p['berthPreference']),
    }));

    this.submitting.set(true);
    this.errorMessage.set('');

    this.reservationApi
      .bookTicket({
        trainNumber: t.trainNumber,
        passengerName: passengers[0].passengerName,
        passengerAge: passengers[0].age,
        passengerGender: passengers[0].gender,
        berthPreference: passengers[0].berthPreference,
        seatsBooked: passengers.length,
        coachClass: raw.coachClass,
        boardingStation: raw.boardingStation.trim(),
        destinationStation: raw.destinationStation.trim(),
        journeyDate: raw.journeyDate,
        bookingType: 'GENERAL',
        passengers,
      })
      .subscribe({
        next: (reservation) => {
          this.submitting.set(false);
          this.reservationApi.trackUserReservation(
            reservation.reservationId,
            reservation.pnrNumber,
            this.auth.username(),
          );
          this.createdReservation.set(reservation);
          this.booked.emit(reservation);
          this.toast.success('Seats Reserved', `PNR ${reservation.pnrNumber}`);
        },
        error: (err) => {
          this.submitting.set(false);
          this.errorMessage.set(extractApiError(err).message);
        },
      });
  }

  proceedToPayment(): void {
    const reservation = this.createdReservation();
    if (!reservation) return;
    const amount = reservation.totalFare ?? this.fareBreakdown().totalFare;
    this.payNow.emit({ reservation, amount });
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

  private refreshAdvice(): void {
    const list = this.passengersArray.getRawValue();
    const hasSenior = list.some((p) => Number(p['age']) >= 60);
    const count = list.length;
    if (this.selectedCoachClass() === 'CC') {
      this.infoNote.set(
        `Chair Car 3+2 configuration${count > 1 ? ' — seats are grouped together where available' : ''}.`,
      );
      return;
    }
    if (hasSenior && count > 1) {
      this.infoNote.set('Senior citizen Lower Berth priority active with group bay clustering.');
    } else if (hasSenior) {
      this.infoNote.set('Senior citizen (60+) automatically prioritized for a Lower Berth.');
    } else if (count > 1) {
      this.infoNote.set(`Group mode (${count} passengers) — berths will be clustered in the same bay where open.`);
    } else {
      this.infoNote.set('Lower berths are automatically prioritized for senior citizens (age 60+).');
    }
  }
}
