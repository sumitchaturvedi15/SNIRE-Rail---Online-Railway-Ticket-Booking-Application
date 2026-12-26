import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import {
  ProfileUpdateRequest,
  RegisterUserRequest,
  SavedPassenger,
  User,
} from '../models/user.model';

@Injectable({ providedIn: 'root' })
export class UserApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = environment.services.user;

  register(payload: RegisterUserRequest): Observable<User> {
    return this.http.post<User>(`${this.baseUrl}/register`, payload);
  }

  getProfile(): Observable<User> {
    return this.http.get<User>(`${this.baseUrl}/profile`);
  }

  updateProfile(payload: ProfileUpdateRequest): Observable<User> {
    return this.http.put<User>(`${this.baseUrl}/profile`, payload);
  }

  findUser(input: string): Observable<User | null> {
    return this.http.get<User | null>(`${this.baseUrl}/find/${encodeURIComponent(input.trim())}`);
  }

  getUserByEmail(email: string): Observable<User> {
    return this.http.get<User>(`${this.baseUrl}/email/${encodeURIComponent(email.trim())}`);
  }

  getAllUsers(): Observable<User[]> {
    return this.http.get<User[]>(`${this.baseUrl}/all`);
  }

  getSavedPassengers(): Observable<SavedPassenger[]> {
    return this.http.get<SavedPassenger[]>(`${this.baseUrl}/passengers`);
  }

  addSavedPassenger(passenger: SavedPassenger): Observable<SavedPassenger> {
    return this.http.post<SavedPassenger>(`${this.baseUrl}/passengers`, passenger);
  }

  deleteSavedPassenger(id: number): Observable<string> {
    return this.http.delete(`${this.baseUrl}/passengers/${id}`, { responseType: 'text' });
  }
}
