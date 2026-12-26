import { CurrencyPipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';
import { ToastService } from '../../../core/services/toast.service';
import { extractApiError } from '../../../core/utils/error-message.util';
import { differentStationsValidator, offsetLocalDate } from '../../../core/utils/validators.util';
import { Reservation } from '../../../models/reservation.model';
import { PopularRoute, StationSuggestion, Train } from '../../../models/train.model';
import { AuthApiService } from '../../../services/auth-api.service';
import { TrainApiService } from '../../../services/train-api.service';
import { BookingModalComponent } from '../../../shared/components/booking-modal/booking-modal.component';
import { PaymentModalComponent } from '../../../shared/components/payment-modal/payment-modal.component';

@Component({
  selector: 'app-train-explorer',
  imports: [
    ReactiveFormsModule,
    CurrencyPipe,
    RouterLink,
    BookingModalComponent,
    PaymentModalComponent,
  ],
  templateUrl: './train-explorer.component.html',
  styleUrl: './train-explorer.component.css',
})
export class TrainExplorerComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly trainApi = inject(TrainApiService);
  private readonly toast = inject(ToastService);
  readonly auth = inject(AuthApiService);
  private dropdownBlurTimer?: ReturnType<typeof setTimeout>;

  readonly trains = signal<Train[]>([]);
  readonly allFleet = signal<Train[]>([]);
  readonly allStations = signal<string[]>([]);
  readonly stationCatalog = signal<StationSuggestion[]>([]);
  readonly popularRoutes = signal<PopularRoute[]>([]);
  readonly loading = signal(false);
  readonly hasSearched = signal(false);
  readonly errorMessage = signal('');
  readonly activeFilterLabel = signal('');
  readonly activeDropdown = signal<'source' | 'destination' | null>(null);
  readonly sourceInputQuery = signal('');
  readonly destinationInputQuery = signal('');

  readonly selectedTrainForBooking = signal<Train | null>(null);
  readonly bookingInitialBoarding = signal<string>('');
  readonly bookingInitialDestination = signal<string>('');
  readonly pendingPayment = signal<{ reservation: Reservation; amount: number } | null>(null);

  readonly minSearchDate = offsetLocalDate(0);
  readonly defaultJourneyDate = offsetLocalDate(1);
  readonly maxSearchDate = offsetLocalDate(120);

  readonly searchForm = this.fb.nonNullable.group(
    {
      source: [''],
      destination: [''],
      journeyDate: [this.defaultJourneyDate],
      trainNumber: [''],
    },
    { validators: differentStationsValidator('source', 'destination') },
  );

  readonly filteredSourceSuggestions = computed(() => {
    return this.filterSuggestions(this.sourceInputQuery(), '');
  });

  readonly filteredDestinationSuggestions = computed(() => {
    return this.filterSuggestions(this.destinationInputQuery(), this.sourceInputQuery());
  });

  ngOnInit(): void {
    this.loadStationSuggestions();

    this.searchForm.controls.source.valueChanges.subscribe((val) => {
      this.sourceInputQuery.set(val || '');
    });
    this.searchForm.controls.destination.valueChanges.subscribe((val) => {
      this.destinationInputQuery.set(val || '');
    });
  }

  swapStations(): void {
    const { source, destination } = this.searchForm.getRawValue();
    this.searchForm.patchValue({ source: destination, destination: source });
    this.sourceInputQuery.set(destination);
    this.destinationInputQuery.set(source);
  }

  openDropdown(which: 'source' | 'destination'): void {
    if (this.dropdownBlurTimer) {
      clearTimeout(this.dropdownBlurTimer);
      this.dropdownBlurTimer = undefined;
    }
    this.activeDropdown.set(which);
  }

  closeDropdownDelayed(which: 'source' | 'destination'): void {
    if (this.dropdownBlurTimer) {
      clearTimeout(this.dropdownBlurTimer);
    }
    this.dropdownBlurTimer = setTimeout(() => {
      if (this.activeDropdown() === which) {
        this.activeDropdown.set(null);
      }
      this.dropdownBlurTimer = undefined;
    }, 150);
  }

  pickStation(which: 'source' | 'destination', suggestion: StationSuggestion): void {
    const value = suggestion.stationName;
    if (which === 'source') {
      this.searchForm.patchValue({ source: value });
      this.sourceInputQuery.set(value);
    } else {
      this.searchForm.patchValue({ destination: value });
      this.destinationInputQuery.set(value);
    }
    this.activeDropdown.set(null);
  }

  applySuggestedRoute(route: PopularRoute): void {
    this.searchForm.patchValue({
      source: route.source,
      destination: route.destination,
      trainNumber: '',
    });
    this.sourceInputQuery.set(route.source);
    this.destinationInputQuery.set(route.destination);
    this.activeDropdown.set(null);
    this.searchByRoute();
  }

  searchByRoute(): void {
    this.searchForm.markAllAsTouched();
    this.activeDropdown.set(null);
    if (this.searchForm.errors?.['sameStation']) {
      this.errorMessage.set('Origin and destination stations must be different.');
      return;
    }

    const { source, destination, journeyDate } = this.searchForm.getRawValue();
    const src = source.trim();
    const dst = destination.trim();

    if (!src && !dst) {
      this.errorMessage.set('Enter at least an origin or destination station to search.');
      return;
    }

    this.loading.set(true);
    this.hasSearched.set(true);
    this.errorMessage.set('');
    this.searchForm.patchValue({ trainNumber: '' });

    this.trainApi.searchTrains(src, dst, journeyDate || undefined).subscribe({
      next: (results) => {
        this.trains.set(results);
        this.activeFilterLabel.set(
          src && dst ? `${src} \u2192 ${dst}` : src ? `From: ${src}` : `To: ${dst}`,
        );
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.trains.set([]);
        this.errorMessage.set(extractApiError(err).message);
      },
    });
  }

  lookupByNumber(): void {
    const trainNo = this.searchForm.controls.trainNumber.value.trim();
    if (!trainNo) {
      this.errorMessage.set('Enter a train number to search.');
      return;
    }

    this.loading.set(true);
    this.hasSearched.set(true);
    this.errorMessage.set('');
    this.activeDropdown.set(null);

    this.trainApi.getTrainByNumber(trainNo).subscribe({
      next: (train) => {
        this.trains.set([train]);
        this.activeFilterLabel.set(`Train #${train.trainNumber}`);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.trains.set([]);
        this.activeFilterLabel.set(`Train #${trainNo}`);
        const parsed = extractApiError(err);
        if (parsed.status !== 404) {
          this.errorMessage.set(parsed.message);
        } else {
          this.toast.info('Train Not Found', parsed.message);
        }
      },
    });
  }

  clearSearch(): void {
    this.searchForm.reset({
      source: '',
      destination: '',
      journeyDate: this.defaultJourneyDate,
      trainNumber: '',
    });
    this.sourceInputQuery.set('');
    this.destinationInputQuery.set('');
    this.trains.set([]);
    this.activeFilterLabel.set('');
    this.errorMessage.set('');
    this.hasSearched.set(false);
  }

  classList(train: Train): string[] {
    if (train.availableClasses && train.availableClasses.trim().length > 0) {
      return train.availableClasses
        .split(',')
        .map((c) => c.trim())
        .filter(Boolean);
    }
    return ['SL', '3A', '2A', '1A', 'CC'];
  }

  formatDuration(mins?: number): string {
    if (!mins || mins <= 0) return '8h 30m';
    const h = Math.floor(mins / 60);
    const m = mins % 60;
    return `${h}h ${m}m`;
  }

  isSegmentMatch(train: Train): boolean {
    if (!train.matchedSource || !train.matchedDestination) return false;
    return (
      train.matchedSource.toLowerCase() !== train.source.toLowerCase() ||
      train.matchedDestination.toLowerCase() !== train.destination.toLowerCase()
    );
  }

  displayFare(train: Train): number {
    return train.dynamicFare ?? train.fare;
  }

  surgePercentage(train: Train): number {
    const mult = train.dynamicMultiplier ?? 1.0;
    return Math.max(0, Math.round((mult - 1.0) * 100));
  }

  pricingBadgeLabel(train: Train): string {
    const pct = this.surgePercentage(train);
    if (pct > 0) {
      return `Dynamic +${pct}%`;
    }
    return 'Standard Fare';
  }

  pricingBadgeClass(train: Train): string {
    const pct = this.surgePercentage(train);
    if (pct >= 30) return 'badge badge-cancelled';
    if (pct > 0) return 'badge badge-pending';
    return 'badge badge-confirmed';
  }

  isStopSelected(stop: string, train: Train): boolean {
    const mSrc = (train.matchedSource || '').toLowerCase();
    const mDst = (train.matchedDestination || '').toLowerCase();
    const s = stop.toLowerCase();
    return s === mSrc || s === mDst;
  }

  openBooking(train: Train): void {
    const formVal = this.searchForm.getRawValue();
    this.bookingInitialBoarding.set(
      train.matchedSource || formVal.source.trim() || train.source,
    );
    this.bookingInitialDestination.set(
      train.matchedDestination || formVal.destination.trim() || train.destination,
    );
    this.selectedTrainForBooking.set(train);
  }

  closeBooking(): void {
    this.selectedTrainForBooking.set(null);
  }

  handleBooked(): void {
    this.refreshSearchedTrainsSilently();
  }

  handlePayNow(event: { reservation: Reservation; amount: number }): void {
    this.selectedTrainForBooking.set(null);
    this.pendingPayment.set(event);
  }

  closePayment(): void {
    this.pendingPayment.set(null);
  }

  handlePaid(): void {
    this.refreshSearchedTrainsSilently();
  }

  private loadStationSuggestions(): void {
    forkJoin({
      trains: this.trainApi.getAllTrains().pipe(catchError(() => of([] as Train[]))),
      stations: this.trainApi.getStationSuggestions().pipe(catchError(() => of([] as StationSuggestion[]))),
      routes: this.trainApi.getPopularRoutes().pipe(catchError(() => of([] as PopularRoute[]))),
    }).subscribe(({ trains, stations, routes }) => {
      this.allFleet.set(trains);
      this.syncStations(trains, stations);
      this.popularRoutes.set(routes);
    });
  }

  private syncStations(list: Train[], backendStations: StationSuggestion[]): void {
    const stations = new Set<string>();
    list.forEach((t) => {
      if (t.source) stations.add(t.source);
      if (t.destination) stations.add(t.destination);
      if (t.intermediateStations) {
        t.intermediateStations.split(',').forEach((s) => {
          if (s.trim()) stations.add(s.trim());
        });
      }
    });
    backendStations.forEach((s) => {
      if (s.stationName) stations.add(s.stationName);
    });
    this.allStations.set(Array.from(stations).sort());

    if (backendStations.length > 0) {
      this.stationCatalog.set(backendStations);
    } else if (list.length > 0) {
      const built: StationSuggestion[] = Array.from(stations)
        .sort()
        .map((name) => ({
          stationName: name,
          stationCode: '',
          displayName: name,
          trainCount: list.filter((t) =>
            [t.source, t.destination, ...(t.intermediateStations?.split(',') ?? [])]
              .map((x) => x.trim().toLowerCase())
              .includes(name.toLowerCase()),
          ).length,
          sampleTrains: [],
          connectedStations: [],
        }));
      this.stationCatalog.set(built);
    }
  }

  private filterSuggestions(query: string, fromSource: string): StationSuggestion[] {
    const catalog = this.stationCatalog();
    const q = query.trim().toLowerCase();
    const from = fromSource.trim().toLowerCase();

    let reachableSet = new Set<string>();
    if (from) {
      const matchedFrom = catalog.find(
        (s) =>
          s.stationName.toLowerCase() === from ||
          s.stationCode.toLowerCase() === from ||
          s.displayName.toLowerCase() === from ||
          s.stationName.toLowerCase().includes(from),
      );
      if (matchedFrom) {
        matchedFrom.connectedStations.forEach((cs) =>
          reachableSet.add(cs.replace(/\s*\([^)]*\)/g, '').trim().toLowerCase()),
        );
      }
    }

    const filtered = catalog.filter((s) => {
      if (from && (s.stationName.toLowerCase() === from || s.stationCode.toLowerCase() === from)) {
        return false;
      }
      if (!q) return true;
      return (
        s.stationName.toLowerCase().includes(q) ||
        s.stationCode.toLowerCase().includes(q) ||
        s.displayName.toLowerCase().includes(q) ||
        s.sampleTrains.some((tr) => tr.toLowerCase().includes(q))
      );
    });

    if (from && reachableSet.size > 0) {
      return [...filtered]
        .sort((a, b) => {
          const aReach = reachableSet.has(a.stationName.toLowerCase());
          const bReach = reachableSet.has(b.stationName.toLowerCase());
          if (aReach !== bReach) return aReach ? -1 : 1;
          return b.trainCount - a.trainCount;
        })
        .slice(0, 8);
    }

    return filtered.slice(0, 8);
  }

  isReachableFromSource(suggestion: StationSuggestion): boolean {
    const from = this.sourceInputQuery().trim().toLowerCase();
    if (!from) return false;
    const matchedFrom = this.stationCatalog().find(
      (s) =>
        s.stationName.toLowerCase() === from ||
        s.stationCode.toLowerCase() === from ||
        s.displayName.toLowerCase() === from ||
        s.stationName.toLowerCase().includes(from),
    );
    if (!matchedFrom) return false;
    return matchedFrom.connectedStations.some(
      (cs) =>
        cs.replace(/\s*\([^)]*\)/g, '').trim().toLowerCase() ===
        suggestion.stationName.toLowerCase(),
    );
  }

  private refreshSearchedTrainsSilently(): void {
    if (!this.hasSearched()) return;
    const { source, destination, journeyDate, trainNumber } = this.searchForm.getRawValue();
    if (trainNumber.trim()) {
      this.trainApi.getTrainByNumber(trainNumber.trim()).subscribe({
        next: (t) => this.trains.set([t]),
      });
    } else if (source.trim() || destination.trim()) {
      this.trainApi.searchTrains(source.trim(), destination.trim(), journeyDate || undefined).subscribe({
        next: (list) => this.trains.set(list),
      });
    }
  }
}
