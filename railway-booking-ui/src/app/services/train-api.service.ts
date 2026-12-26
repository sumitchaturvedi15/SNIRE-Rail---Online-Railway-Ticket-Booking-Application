import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import {
  DynamicFareQuote,
  MessagingStatus,
  PopularRoute,
  RailwayEvent,
  StationSuggestion,
  Train,
  TrainStatus,
} from '../models/train.model';

@Injectable({ providedIn: 'root' })
export class TrainApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = environment.services.train;

  getAllTrains(): Observable<Train[]> {
    return this.http.get<Train[]>(`${this.baseUrl}/all`);
  }

  searchTrains(source: string, destination: string, journeyDate?: string): Observable<Train[]> {
    let params = new HttpParams()
      .set('source', source.trim())
      .set('destination', destination.trim());
    if (journeyDate && journeyDate.trim()) {
      params = params.set('journeyDate', journeyDate.trim());
    }
    return this.http.get<Train[]>(`${this.baseUrl}/search`, { params });
  }

  getStationSuggestions(query = '', from = ''): Observable<StationSuggestion[]> {
    let params = new HttpParams();
    if (query.trim()) {
      params = params.set('q', query.trim());
    }
    if (from.trim()) {
      params = params.set('from', from.trim());
    }
    return this.http.get<StationSuggestion[]>(`${this.baseUrl}/stations`, { params });
  }

  getPopularRoutes(): Observable<PopularRoute[]> {
    return this.http.get<PopularRoute[]>(`${this.baseUrl}/popular-routes`);
  }

  getFareQuote(
    trainNumber: string,
    source: string,
    destination: string,
    coachClass: string,
    journeyDate?: string,
    tatkal = false,
  ): Observable<DynamicFareQuote> {
    let params = new HttpParams()
      .set('trainNumber', trainNumber.trim())
      .set('source', source.trim())
      .set('destination', destination.trim())
      .set('coachClass', coachClass)
      .set('tatkal', String(tatkal));
    if (journeyDate && journeyDate.trim()) {
      params = params.set('journeyDate', journeyDate.trim());
    }
    return this.http.get<DynamicFareQuote>(`${this.baseUrl}/quote`, { params });
  }

  getTrainByNumber(trainNumber: string): Observable<Train> {
    return this.http.get<Train>(`${this.baseUrl}/number/${encodeURIComponent(trainNumber.trim())}`);
  }

  addTrain(train: Train): Observable<Train> {
    return this.http.post<Train>(`${this.baseUrl}/add`, train);
  }

  updateTrain(trainNumber: string, train: Train): Observable<Train> {
    return this.http.put<Train>(
      `${this.baseUrl}/update/${encodeURIComponent(trainNumber.trim())}`,
      train,
    );
  }

  deleteTrain(trainNumber: string): Observable<string> {
    return this.http.delete(`${this.baseUrl}/delete/${encodeURIComponent(trainNumber.trim())}`, {
      responseType: 'text',
    });
  }

  decreaseSeat(trainNumber: string, count = 1): Observable<Train> {
    const params = new HttpParams().set('count', count);
    return this.http.put<Train>(
      `${this.baseUrl}/decrease-seat/${encodeURIComponent(trainNumber.trim())}`,
      null,
      { params },
    );
  }

  increaseSeat(trainNumber: string, count = 1): Observable<Train> {
    const params = new HttpParams().set('count', count);
    return this.http.put<Train>(
      `${this.baseUrl}/increase-seat/${encodeURIComponent(trainNumber.trim())}`,
      null,
      { params },
    );
  }

  getTrainStatus(trainNumber: string, date?: string): Observable<TrainStatus> {
    const url = `${this.baseUrl}/status/${encodeURIComponent(trainNumber.trim())}`;
    if (date && date.trim()) {
      const params = new HttpParams().set('date', date.trim());
      return this.http.get<TrainStatus>(url, { params });
    }
    return this.http.get<TrainStatus>(url);
  }

  getAvailableClasses(trainNumber: string): Observable<string[]> {
    return this.http.get<string[]>(
      `${this.baseUrl}/classes/${encodeURIComponent(trainNumber.trim())}`,
    );
  }

  seedDemoTrains(): Observable<Train[]> {
    return this.http.post<Train[]>(`${this.baseUrl}/seed-demo`, null);
  }

  getRecentEvents(): Observable<RailwayEvent[]> {
    return this.http.get<RailwayEvent[]>(`${this.baseUrl}/events`);
  }

  getMessagingStatus(): Observable<MessagingStatus> {
    return this.http.get<MessagingStatus>(`${this.baseUrl}/messaging-status`);
  }
}
