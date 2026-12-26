import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { Subscription, catchError, interval, of, switchMap } from 'rxjs';
import { extractApiError } from '../../../core/utils/error-message.util';
import { Train, TrainStatus } from '../../../models/train.model';
import { TrainApiService } from '../../../services/train-api.service';

interface QuickTrainChip {
  trainNumber: string;
  trainName: string;
}

const DEFAULT_POPULAR_TRAINS: QuickTrainChip[] = [
  { trainNumber: '12002', trainName: 'Bhopal Shatabdi' },
  { trainNumber: '12951', trainName: 'Mumbai Rajdhani' },
  { trainNumber: '12627', trainName: 'Karnataka Exp' },
  { trainNumber: '11652', trainName: 'Singrauli Intercity' },
  { trainNumber: '11448', trainName: 'Shaktipunj Exp' },
  { trainNumber: '12840', trainName: 'Chennai Mail' },
];

@Component({
  selector: 'app-train-status',
  imports: [ReactiveFormsModule],
  templateUrl: './train-status.component.html',
  styleUrl: './train-status.component.css',
})
export class TrainStatusComponent implements OnInit, OnDestroy {
  private readonly trainApi = inject(TrainApiService);
  private readonly route = inject(ActivatedRoute);
  private pollSub?: Subscription;
  private activeReqSub?: Subscription;

  readonly trainNumberControl = new FormControl('');
  readonly journeyDateControl = new FormControl('');
  readonly fleetTrains = signal<Train[]>([]);
  readonly status = signal<TrainStatus | null>(null);
  readonly loading = signal(false);
  readonly errorMessage = signal('');
  readonly isPolling = signal(false);
  readonly lastRefreshed = signal('');
  readonly activeTrainNumber = signal('');

  readonly quickTrains = computed<QuickTrainChip[]>(() => {
    const fleet = this.fleetTrains();
    if (!fleet.length) {
      return DEFAULT_POPULAR_TRAINS;
    }
    const seen = new Set<string>();
    const chips: QuickTrainChip[] = [];
    for (const t of fleet) {
      if (t.trainNumber && !seen.has(t.trainNumber)) {
        seen.add(t.trainNumber);
        chips.push({ trainNumber: t.trainNumber, trainName: t.trainName });
      }
      if (chips.length >= 6) break;
    }
    return chips;
  });

  ngOnInit(): void {
    this.trainApi
      .getAllTrains()
      .pipe(catchError(() => of([] as Train[])))
      .subscribe((list) => this.fleetTrains.set(list));

    this.route.queryParamMap.subscribe((params) => {
      const num = params.get('train');
      const date = params.get('date');
      if (date) {
        this.journeyDateControl.setValue(date);
      }
      if (num) {
        this.trainNumberControl.setValue(num);
        this.search(num);
      }
    });
  }

  ngOnDestroy(): void {
    this.activeReqSub?.unsubscribe();
    this.stopPolling();
  }

  search(overrideNum?: string): void {
    const num = (overrideNum ?? this.trainNumberControl.value ?? '').trim();
    if (!num) {
      this.errorMessage.set('Please enter a 5-digit Indian Railways train number.');
      return;
    }

    const selectedDate = (this.journeyDateControl.value ?? '').trim() || undefined;
    this.trainNumberControl.setValue(num);
    this.activeTrainNumber.set(num);
    this.activeReqSub?.unsubscribe();
    this.stopPolling();
    this.loading.set(true);
    this.errorMessage.set('');

    this.activeReqSub = this.trainApi.getTrainStatus(num, selectedDate).subscribe({
      next: (s) => {
        this.status.set(s);
        this.loading.set(false);
        this.lastRefreshed.set(new Date().toLocaleTimeString());
        this.startPolling(num, selectedDate);
      },
      error: (err) => {
        this.loading.set(false);
        this.status.set(null);
        this.errorMessage.set(extractApiError(err).message);
      },
    });
  }

  refreshNow(): void {
    const num = this.activeTrainNumber() || (this.trainNumberControl.value ?? '').trim();
    if (num) {
      this.search(num);
    }
  }

  setDatePreset(preset: 'auto' | 'today' | 'yesterday'): void {
    if (preset === 'auto') {
      this.journeyDateControl.setValue('');
    } else {
      const d = new Date();
      if (preset === 'yesterday') {
        d.setDate(d.getDate() - 1);
      }
      const yyyy = d.getFullYear();
      const mm = String(d.getMonth() + 1).padStart(2, '0');
      const dd = String(d.getDate()).padStart(2, '0');
      this.journeyDateControl.setValue(`${yyyy}-${mm}-${dd}`);
    }
    const current = (this.trainNumberControl.value ?? '').trim();
    if (current) {
      this.search(current);
    }
  }

  togglePolling(): void {
    const num = this.activeTrainNumber();
    if (!num) return;
    if (this.isPolling()) {
      this.stopPolling();
    } else {
      const selectedDate = (this.journeyDateControl.value ?? '').trim() || undefined;
      this.startPolling(num, selectedDate);
    }
  }

  startPolling(trainNumber: string, date?: string): void {
    this.stopPolling();
    this.isPolling.set(true);
    this.pollSub = interval(30000)
      .pipe(
        switchMap(() =>
          this.trainApi.getTrainStatus(trainNumber, date).pipe(catchError(() => of(null))),
        ),
      )
      .subscribe((s) => {
        if (s) {
          this.status.set(s);
          this.lastRefreshed.set(new Date().toLocaleTimeString());
        }
      });
  }

  stopPolling(): void {
    this.pollSub?.unsubscribe();
    this.pollSub = undefined;
    this.isPolling.set(false);
  }

  isLiveSource(dataSource?: string): boolean {
    return dataSource === 'LOKO_IXIGO' || dataSource === 'LOKO_WIMT';
  }

  sourceLabel(dataSource?: string): string {
    switch (dataSource) {
      case 'LOKO_IXIGO':
        return 'Live · Loko (ixigo)';
      case 'LOKO_WIMT':
        return 'Live · Loko (WIMT)';
      case 'SIMULATED_FALLBACK':
        return 'Schedule Fallback';
      case 'SIMULATED':
        return 'Schedule Estimate';
      default:
        return 'Live Tracker';
    }
  }

  statusLabel(status: string): string {
    switch (status) {
      case 'ON_TIME':
        return 'Running On Time';
      case 'DELAYED':
        return 'Running Late';
      case 'ARRIVED':
        return 'Arrived at Destination';
      case 'NOT_STARTED':
        return 'Scheduled / Not Departed';
      case 'CANCELLED':
        return 'Cancelled';
      default:
        return status;
    }
  }

  stopDelayLabel(delayMinutes?: number): string {
    if (!delayMinutes) return 'On Time';
    if (delayMinutes > 0) return `+${delayMinutes}m`;
    return `${Math.abs(delayMinutes)}m early`;
  }
}
