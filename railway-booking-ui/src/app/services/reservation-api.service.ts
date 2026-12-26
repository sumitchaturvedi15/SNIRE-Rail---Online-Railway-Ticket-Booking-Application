import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import { BookTicketRequest, CoachMap, Reservation } from '../models/reservation.model';

const GLOBAL_RESERVATION_IDS_KEY = 'snire_my_reservation_ids';

@Injectable({ providedIn: 'root' })
export class ReservationApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = environment.services.reservation;

  private readonly myReservationIdsState = signal<number[]>(this.restoreMyReservationIds());
  readonly myReservationIds = this.myReservationIdsState.asReadonly();

  bookTicket(request: BookTicketRequest): Observable<Reservation> {
    return this.http.post<Reservation>(`${this.baseUrl}/book`, request);
  }

  getAllReservations(): Observable<Reservation[]> {
    return this.http.get<Reservation[]>(`${this.baseUrl}/all`);
  }

  getMyReservations(): Observable<Reservation[]> {
    return this.http.get<Reservation[]>(`${this.baseUrl}/my`);
  }

  getReservationById(id: number): Observable<Reservation> {
    return this.http.get<Reservation>(`${this.baseUrl}/${id}`);
  }

  getReservationByPnr(pnr: string): Observable<Reservation> {
    return this.http.get<Reservation>(`${this.baseUrl}/pnr/${encodeURIComponent(pnr.trim())}`);
  }

  cancelReservation(id: number): Observable<string> {
    return this.http.put(`${this.baseUrl}/cancel/${id}`, null, { responseType: 'text' });
  }

  confirmReservation(reservationId: number): Observable<string> {
    return this.http.put(`${this.baseUrl}/confirm/${reservationId}`, null, {
      responseType: 'text',
    });
  }

  getOccupiedBerths(trainNumber: string, journeyDate: string, coachClass: string): Observable<string[]> {
    return this.http.get<string[]>(
      `${this.baseUrl}/berths/${encodeURIComponent(trainNumber.trim())}/${journeyDate}/${coachClass}`,
    );
  }

  getCoachMap(trainNumber: string, journeyDate: string, coachClass: string): Observable<CoachMap> {
    return this.http.get<CoachMap>(
      `${this.baseUrl}/coach-map/${encodeURIComponent(trainNumber.trim())}/${journeyDate}/${coachClass}`,
    );
  }

  getQueueStats(
    trainNumber: string,
    journeyDate: string,
  ): Observable<{ trainNumber: string; journeyDate: string; racCount: number; waitlistCount: number }> {
    return this.http.get<{ trainNumber: string; journeyDate: string; racCount: number; waitlistCount: number }>(
      `${this.baseUrl}/waitlist/${encodeURIComponent(trainNumber.trim())}/${journeyDate}`,
    );
  }

  trackUserReservation(id?: number, pnr?: string, username?: string): void {
    if (id) {
      this.trackMyReservationId(id);
    }
    if (!username) {
      return;
    }
    const cleanUser = username.trim().toLowerCase();
    const userStorageKey = `snire_res_${cleanUser}`;
    try {
      const raw = localStorage.getItem(userStorageKey);
      const data: { ids: number[]; pnrs: string[] } = raw ? JSON.parse(raw) : { ids: [], pnrs: [] };
      if (id && !data.ids.includes(id)) {
        data.ids.unshift(id);
      }
      if (pnr) {
        const cleanPnr = pnr.trim().toUpperCase();
        if (!data.pnrs.includes(cleanPnr)) {
          data.pnrs.unshift(cleanPnr);
        }
      }
      localStorage.setItem(userStorageKey, JSON.stringify(data));
    } catch {
      // Ignore storage errors
    }
  }

  getUserReservationIds(username?: string): number[] {
    if (!username) return [];
    const clean = username.trim().toLowerCase();
    for (const prefix of ['snire_res_', 'bookongo_res_']) {
      try {
        const raw = localStorage.getItem(`${prefix}${clean}`);
        if (raw) {
          const parsed = JSON.parse(raw);
          if (Array.isArray(parsed?.ids)) return parsed.ids;
        }
      } catch {
        // Ignore
      }
    }
    return [];
  }

  getUserPnrs(username?: string): string[] {
    if (!username) return [];
    const clean = username.trim().toLowerCase();
    for (const prefix of ['snire_res_', 'bookongo_res_']) {
      try {
        const raw = localStorage.getItem(`${prefix}${clean}`);
        if (raw) {
          const parsed = JSON.parse(raw);
          if (Array.isArray(parsed?.pnrs)) return parsed.pnrs;
        }
      } catch {
        // Ignore
      }
    }
    return [];
  }

  isUserReservation(r: Reservation, currentUsername: string): boolean {
    if (!currentUsername) return false;
    const u = currentUsername.trim().toLowerCase();
    const bookedBy = (r.bookedBy || '').trim().toLowerCase();
    if (bookedBy && bookedBy === u) {
      return true;
    }

    const pName = (r.passengerName || '').trim().toLowerCase();
    if (pName && (pName === u || pName.includes(u) || u.includes(pName))) {
      return true;
    }

    if (r.reservationId) {
      if (this.getUserReservationIds(u).includes(r.reservationId)) {
        return true;
      }
      if (this.myReservationIdsState().includes(r.reservationId)) {
        return true;
      }
    }

    if (r.pnrNumber) {
      const cleanPnr = r.pnrNumber.trim().toUpperCase();
      if (this.getUserPnrs(u).includes(cleanPnr)) {
        return true;
      }
    }

    return false;
  }

  trackMyReservationId(id?: number): void {
    if (!id) {
      return;
    }
    this.myReservationIdsState.update((ids) => {
      if (ids.includes(id)) {
        return ids;
      }
      const next = [id, ...ids].slice(0, 50);
      try {
        localStorage.setItem(GLOBAL_RESERVATION_IDS_KEY, JSON.stringify(next));
      } catch {
        // Ignore storage errors
      }
      return next;
    });
  }

  private restoreMyReservationIds(): number[] {
    try {
      for (const key of [GLOBAL_RESERVATION_IDS_KEY, 'bookongo_my_reservation_ids', 'railway_my_reservation_ids']) {
        const val = localStorage.getItem(key);
        if (val) {
          return JSON.parse(val) as number[];
        }
      }
      return [];
    } catch {
      return [];
    }
  }
}
