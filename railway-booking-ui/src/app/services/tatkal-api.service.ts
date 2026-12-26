import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import {
  TatkalBookingRequest,
  TatkalReservation,
  TatkalWindowStatus,
} from '../models/reservation.model';

@Injectable({ providedIn: 'root' })
export class TatkalApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = environment.services.tatkal;

  bookTatkal(request: TatkalBookingRequest): Observable<TatkalReservation> {
    return this.http.post<TatkalReservation>(`${this.baseUrl}/book`, request);
  }

  getWindowStatus(
    trainNumber: string,
    journeyDate: string,
    coachClass: string,
  ): Observable<TatkalWindowStatus> {
    const params = new HttpParams()
      .set('trainNumber', trainNumber.trim())
      .set('journeyDate', journeyDate)
      .set('coachClass', coachClass);
    return this.http.get<TatkalWindowStatus>(`${this.baseUrl}/window-status`, { params });
  }

  getAllTatkal(): Observable<TatkalReservation[]> {
    return this.http.get<TatkalReservation[]>(`${this.baseUrl}/all`);
  }

  getMyTatkal(): Observable<TatkalReservation[]> {
    return this.http.get<TatkalReservation[]>(`${this.baseUrl}/my`);
  }

  getTatkalById(id: number): Observable<TatkalReservation> {
    return this.http.get<TatkalReservation>(`${this.baseUrl}/${id}`);
  }

  getTatkalByPnr(pnr: string): Observable<TatkalReservation> {
    return this.http.get<TatkalReservation>(`${this.baseUrl}/pnr/${encodeURIComponent(pnr.trim())}`);
  }

  cancelTatkal(id: number): Observable<string> {
    return this.http.put(`${this.baseUrl}/cancel/${id}`, null, { responseType: 'text' });
  }

  confirmTatkal(id: number): Observable<string> {
    return this.http.put(`${this.baseUrl}/confirm/${id}`, null, { responseType: 'text' });
  }

  getTatkalForTrain(trainNumber: string, journeyDate: string): Observable<TatkalReservation[]> {
    return this.http.get<TatkalReservation[]>(
      `${this.baseUrl}/train/${encodeURIComponent(trainNumber.trim())}/${journeyDate}`,
    );
  }
}
