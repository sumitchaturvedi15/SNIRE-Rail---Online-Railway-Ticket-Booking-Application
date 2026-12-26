import { Component, OnChanges, computed, inject, input, output, signal } from '@angular/core';
import { catchError, of } from 'rxjs';
import { BerthSlot, CoachClass, CoachMap } from '../../../models/reservation.model';
import { ReservationApiService } from '../../../services/reservation-api.service';

@Component({
  selector: 'app-seat-map',
  imports: [],
  templateUrl: './seat-map.component.html',
  styleUrl: './seat-map.component.css',
})
export class SeatMapComponent implements OnChanges {
  private readonly reservationApi = inject(ReservationApiService);

  readonly trainNumber = input.required<string>();
  readonly journeyDate = input.required<string>();
  readonly coachClass = input.required<CoachClass>();
  readonly preferredType = input<string>('LOWER');
  readonly berthSelected = output<BerthSlot>();

  readonly loading = signal(false);
  readonly coachMap = signal<CoachMap | null>(null);
  readonly selectedCoach = signal('S1');
  readonly selectedBerthKey = signal<string | null>(null);

  readonly coachBerths = computed(() => {
    const map = this.coachMap();
    if (!map) return [];
    const coach = this.selectedCoach();
    return map.berths.filter((b) => b.coachNumber === coach);
  });

  readonly bays = computed(() => {
    const list = this.coachBerths();
    const groups = new Map<number, BerthSlot[]>();
    for (const slot of list) {
      const existing = groups.get(slot.bayNumber) ?? [];
      existing.push(slot);
      groups.set(slot.bayNumber, existing);
    }
    return Array.from(groups.entries()).map(([bayNumber, slots]) => ({ bayNumber, slots }));
  });

  ngOnChanges(): void {
    this.loadMap();
  }

  loadMap(): void {
    const num = this.trainNumber();
    const date = this.journeyDate();
    const cls = this.coachClass() || 'SL';
    if (!num || !date) return;

    this.loading.set(true);
    this.reservationApi
      .getCoachMap(num, date, cls)
      .pipe(catchError(() => of(this.buildOfflinePreview(num, date, cls))))
      .subscribe((map) => {
        this.coachMap.set(map);
        if (map.coachNumbers.length > 0 && !map.coachNumbers.includes(this.selectedCoach())) {
          this.selectedCoach.set(map.coachNumbers[0]);
        }
        this.loading.set(false);
      });
  }

  selectCoach(coach: string): void {
    this.selectedCoach.set(coach);
  }

  pickBerth(slot: BerthSlot): void {
    if (slot.occupied) return;
    this.selectedBerthKey.set(`${slot.coachNumber}-${slot.berthNumber}`);
    this.berthSelected.emit(slot);
  }

  shortType(type: string): string {
    switch (type) {
      case 'LOWER':
        return 'LB';
      case 'MIDDLE':
        return 'MB';
      case 'UPPER':
        return 'UB';
      case 'SIDE_LOWER':
        return 'SL';
      case 'SIDE_UPPER':
        return 'SU';
      case 'WINDOW':
        return 'W';
      case 'AISLE':
        return 'A';
      default:
        return type.slice(0, 2);
    }
  }

  private buildOfflinePreview(trainNumber: string, journeyDate: string, coachClass: string): CoachMap {
    const cls = (coachClass || 'SL').toUpperCase();
    const prefix = cls === '3A' ? 'B' : cls === '2A' ? 'A' : cls === '1A' ? 'H' : cls === 'CC' ? 'C' : 'S';
    const perCoach = cls === '3A' ? 64 : cls === '2A' ? 48 : cls === '1A' ? 24 : cls === 'CC' ? 78 : 72;
    const baySize = cls === '2A' ? 6 : cls === '1A' ? 4 : cls === 'CC' ? 5 : 8;
    const coach = `${prefix}1`;
    const berths: BerthSlot[] = [];

    for (let b = 1; b <= perCoach; b++) {
      let berthType = 'LOWER';
      if (cls === 'CC') {
        const pos = ((b - 1) % 5) + 1;
        berthType = pos === 1 || pos === 5 ? 'WINDOW' : pos === 2 ? 'MIDDLE' : 'AISLE';
      } else if (cls === '1A') {
        const pos = ((b - 1) % 4) + 1;
        berthType = pos === 1 || pos === 3 ? 'LOWER' : 'UPPER';
      } else if (cls === '2A') {
        const pos = ((b - 1) % 6) + 1;
        berthType = pos === 1 || pos === 3 ? 'LOWER' : pos === 2 || pos === 4 ? 'UPPER' : pos === 5 ? 'SIDE_LOWER' : 'SIDE_UPPER';
      } else {
        const pos = ((b - 1) % 8) + 1;
        berthType = pos === 1 || pos === 4 ? 'LOWER' : pos === 2 || pos === 5 ? 'MIDDLE' : pos === 3 || pos === 6 ? 'UPPER' : pos === 7 ? 'SIDE_LOWER' : 'SIDE_UPPER';
      }
      berths.push({
        coachNumber: coach,
        berthNumber: b,
        berthType,
        bayNumber: Math.floor((b - 1) / baySize) + 1,
        occupied: false,
        seniorFriendly: berthType === 'LOWER' || berthType === 'SIDE_LOWER' || berthType === 'WINDOW',
      });
    }

    return {
      trainNumber,
      journeyDate,
      coachClass: cls,
      coachPrefix: prefix,
      berthsPerCoach: perCoach,
      baySize,
      coachNumbers: [coach],
      berths,
      occupiedCount: 0,
      totalCapacity: perCoach,
    };
  }
}
