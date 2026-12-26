import { CurrencyPipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import {
  AbstractControl,
  FormBuilder,
  FormsModule,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { ToastService } from '../../../core/services/toast.service';
import { extractApiError } from '../../../core/utils/error-message.util';
import {
  TIME_24H_PATTERN,
  differentStationsValidator,
} from '../../../core/utils/validators.util';
import { Train } from '../../../models/train.model';
import { TrainApiService } from '../../../services/train-api.service';

function trainCapacityValidator(group: AbstractControl): ValidationErrors | null {
  const total = Number(group.get('totalSeats')?.value);
  const available = Number(group.get('availableSeats')?.value);
  const tatkalQuota = Number(group.get('tatkalQuota')?.value);
  const tatkalAvail = Number(group.get('tatkalAvailable')?.value);

  const errors: ValidationErrors = {};
  if (Number.isFinite(total) && Number.isFinite(available) && available > total) {
    errors['availableExceedsTotal'] = true;
  }
  if (Number.isFinite(tatkalQuota) && Number.isFinite(tatkalAvail) && tatkalAvail > tatkalQuota) {
    errors['tatkalExceedsQuota'] = true;
  }
  return Object.keys(errors).length > 0 ? errors : null;
}

@Component({
  selector: 'app-train-manager',
  imports: [ReactiveFormsModule, FormsModule, CurrencyPipe],
  templateUrl: './train-manager.component.html',
  styleUrl: './train-manager.component.css',
})
export class TrainManagerComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly trainApi = inject(TrainApiService);
  private readonly toast = inject(ToastService);

  readonly trains = signal<Train[]>([]);
  readonly loading = signal(true);
  readonly saving = signal(false);
  readonly editingTrainNumber = signal<string | null>(null);
  readonly confirmDeleteNumber = signal<string | null>(null);
  readonly filterQuery = signal('');
  readonly formError = signal('');
  readonly fieldErrors = signal<Record<string, string>>({});

  readonly filteredTrains = computed(() => {
    const q = this.filterQuery().trim().toLowerCase();
    const list = this.trains();
    if (!q) {
      return list;
    }
    return list.filter(
      (t) =>
        t.trainNumber.toLowerCase().includes(q) ||
        t.trainName.toLowerCase().includes(q) ||
        t.source.toLowerCase().includes(q) ||
        t.destination.toLowerCase().includes(q) ||
        (t.intermediateStations || '').toLowerCase().includes(q),
    );
  });

  readonly trainForm = this.fb.nonNullable.group(
    {
      trainNumber: ['', [Validators.required, Validators.pattern(/^[A-Za-z0-9]{2,10}$/)]],
      trainName: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(80)]],
      source: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(60)]],
      destination: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(60)]],
      totalSeats: [200, [Validators.required, Validators.min(1), Validators.max(5000)]],
      availableSeats: [120, [Validators.required, Validators.min(0), Validators.max(5000)]],
      fare: [850, [Validators.required, Validators.min(1), Validators.max(50000)]],
      tatkalQuota: [40, [Validators.required, Validators.min(0), Validators.max(1000)]],
      tatkalAvailable: [40, [Validators.required, Validators.min(0), Validators.max(1000)]],
      departureTime: ['08:00', [Validators.required, Validators.pattern(TIME_24H_PATTERN)]],
      arrivalTime: ['16:30', [Validators.required, Validators.pattern(TIME_24H_PATTERN)]],
      distanceKm: [450, [Validators.required, Validators.min(10), Validators.max(10000)]],
      trainType: ['EXPRESS', [Validators.required]],
      availableClasses: ['SL,3A,2A,1A,CC', [Validators.required]],
      intermediateStations: ['', [Validators.maxLength(1000)]],
    },
    { validators: [trainCapacityValidator, differentStationsValidator('source', 'destination')] },
  );

  ngOnInit(): void {
    this.loadTrains();
  }

  loadTrains(): void {
    this.loading.set(true);
    this.confirmDeleteNumber.set(null);
    this.trainApi.getAllTrains().subscribe({
      next: (list) => {
        this.trains.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.toast.error('Failed to Load Trains', extractApiError(err).message);
      },
    });
  }

  seedDemoFleet(): void {
    this.loading.set(true);
    this.trainApi.seedDemoTrains().subscribe({
      next: () => {
        this.toast.success('Fleet Seeded', 'Loaded sample Indian Railways trains.');
        this.loadTrains();
      },
      error: (err) => {
        this.loading.set(false);
        this.toast.error('Seed Failed', extractApiError(err).message);
      },
    });
  }

  startEdit(train: Train): void {
    this.editingTrainNumber.set(train.trainNumber);
    this.confirmDeleteNumber.set(null);
    this.formError.set('');
    this.fieldErrors.set({});
    this.trainForm.patchValue({
      trainNumber: train.trainNumber,
      trainName: train.trainName,
      source: train.source,
      destination: train.destination,
      totalSeats: train.totalSeats,
      availableSeats: train.availableSeats,
      fare: train.fare,
      tatkalQuota: train.tatkalQuota ?? 40,
      tatkalAvailable: train.tatkalAvailable ?? 40,
      departureTime: train.departureTime || '08:00',
      arrivalTime: train.arrivalTime || '16:30',
      distanceKm: train.distanceKm || 450,
      trainType: train.trainType || 'EXPRESS',
      availableClasses: train.availableClasses || 'SL,3A,2A,1A,CC',
      intermediateStations: train.intermediateStations || '',
    });
    this.trainForm.controls.trainNumber.disable();
  }

  resetForm(): void {
    this.editingTrainNumber.set(null);
    this.formError.set('');
    this.fieldErrors.set({});
    this.trainForm.controls.trainNumber.enable();
    this.trainForm.reset({
      trainNumber: '',
      trainName: '',
      source: '',
      destination: '',
      totalSeats: 200,
      availableSeats: 120,
      fare: 850,
      tatkalQuota: 40,
      tatkalAvailable: 40,
      departureTime: '08:00',
      arrivalTime: '16:30',
      distanceKm: 450,
      trainType: 'EXPRESS',
      availableClasses: 'SL,3A,2A,1A,CC',
      intermediateStations: '',
    });
  }

  onSubmit(): void {
    if (this.trainForm.invalid || this.saving()) {
      this.trainForm.markAllAsTouched();
      return;
    }

    this.saving.set(true);
    this.formError.set('');
    this.fieldErrors.set({});

    const raw = this.trainForm.getRawValue();
    const payload: Train = {
      trainNumber: raw.trainNumber.trim(),
      trainName: raw.trainName.trim(),
      source: raw.source.trim(),
      destination: raw.destination.trim(),
      totalSeats: Number(raw.totalSeats),
      availableSeats: Number(raw.availableSeats),
      fare: Number(raw.fare),
      tatkalQuota: Number(raw.tatkalQuota),
      tatkalAvailable: Number(raw.tatkalAvailable),
      departureTime: raw.departureTime.trim(),
      arrivalTime: raw.arrivalTime.trim(),
      distanceKm: Number(raw.distanceKm),
      trainType: raw.trainType.trim(),
      availableClasses: raw.availableClasses.trim(),
      intermediateStations: raw.intermediateStations.trim(),
    };

    const editingNumber = this.editingTrainNumber();
    const request$ = editingNumber
      ? this.trainApi.updateTrain(editingNumber, payload)
      : this.trainApi.addTrain(payload);

    request$.subscribe({
      next: (saved) => {
        this.saving.set(false);
        this.toast.success(
          editingNumber ? 'Train Updated' : 'Train Added',
          `#${saved.trainNumber} ${saved.trainName} saved.`,
        );
        this.resetForm();
        this.loadTrains();
      },
      error: (err) => {
        this.saving.set(false);
        const parsed = extractApiError(err);
        this.formError.set(parsed.message);
        if (parsed.fieldErrors) {
          this.fieldErrors.set(parsed.fieldErrors);
        }
      },
    });
  }

  adjustSeats(train: Train, delta: 1 | -1): void {
    const call$ =
      delta > 0
        ? this.trainApi.increaseSeat(train.trainNumber, 1)
        : this.trainApi.decreaseSeat(train.trainNumber, 1);

    call$.subscribe({
      next: (updated) => {
        this.trains.update((list) =>
          list.map((t) => (t.trainNumber === updated.trainNumber ? updated : t)),
        );
      },
      error: (err) => {
        this.toast.error('Seat Update Failed', extractApiError(err).message);
      },
    });
  }

  requestDelete(train: Train): void {
    this.confirmDeleteNumber.set(train.trainNumber);
  }

  cancelDelete(): void {
    this.confirmDeleteNumber.set(null);
  }

  deleteTrain(train: Train): void {
    this.confirmDeleteNumber.set(null);
    this.trainApi.deleteTrain(train.trainNumber).subscribe({
      next: (msg) => {
        this.toast.success('Train Deleted', msg);
        if (this.editingTrainNumber() === train.trainNumber) {
          this.resetForm();
        }
        this.loadTrains();
      },
      error: (err) => {
        this.toast.error('Delete Failed', extractApiError(err).message);
      },
    });
  }
}
