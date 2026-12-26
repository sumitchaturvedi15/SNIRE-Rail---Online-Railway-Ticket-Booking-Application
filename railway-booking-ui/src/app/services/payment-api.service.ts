import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, map, tap } from 'rxjs';
import { environment } from '../../environments/environment';
import {
  Payment,
  PaymentOrderResponse,
  PaymentRequest,
  PaymentSuccessRequest,
  RecentOrderRecord,
} from '../models/payment.model';

const RECENT_ORDERS_KEY = 'railway_recent_orders';

@Injectable({ providedIn: 'root' })
export class PaymentApiService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = environment.services.payment;

  private readonly recentOrdersState = signal<RecentOrderRecord[]>(this.restoreRecentOrders());
  readonly recentOrders = this.recentOrdersState.asReadonly();

  createOrder(request: PaymentRequest, pnrNumber?: string): Observable<PaymentOrderResponse> {
    return this.http.post(`${this.baseUrl}/create-order`, request, { responseType: 'text' }).pipe(
      map((raw) => JSON.parse(raw) as PaymentOrderResponse),
      tap((order) => {
        this.upsertRecentOrder({
          orderId: order.id,
          reservationId: request.reservationId,
          pnrNumber,
          amount: request.amount,
          createdAt: new Date().toISOString(),
          status: 'PENDING',
        });
      }),
    );
  }

  paymentSuccess(request: PaymentSuccessRequest): Observable<string> {
    return this.http.post(`${this.baseUrl}/success`, request, { responseType: 'text' }).pipe(
      tap((responseText) => {
        if (responseText.toLowerCase().includes('successful')) {
          this.markOrderSuccess(request.orderId);
        }
      }),
    );
  }

  getPaymentStatus(orderId: string): Observable<Payment | null> {
    return this.http.get<Payment | null>(`${this.baseUrl}/${encodeURIComponent(orderId.trim())}`);
  }

  getPaymentsByReservation(
    reservationId: number,
    category?: 'REGULAR' | 'TATKAL',
  ): Observable<Payment[]> {
    let params = new HttpParams();
    if (category) {
      params = params.set('category', category);
    }
    return this.http.get<Payment[]>(`${this.baseUrl}/reservation/${reservationId}`, { params });
  }

  getAllPayments(): Observable<Payment[]> {
    return this.http.get<Payment[]>(`${this.baseUrl}/all`);
  }

  loadRazorpayCheckoutScript(): Promise<boolean> {
    if (typeof window === 'undefined') {
      return Promise.resolve(false);
    }
    if ((window as unknown as { Razorpay?: unknown }).Razorpay) {
      return Promise.resolve(true);
    }

    return new Promise((resolve) => {
      const script = document.createElement('script');
      script.src = 'https://checkout.razorpay.com/v1/checkout.js';
      script.async = true;
      script.onload = () => resolve(true);
      script.onerror = () => resolve(false);
      document.body.appendChild(script);
    });
  }

  private upsertRecentOrder(entry: RecentOrderRecord): void {
    this.recentOrdersState.update((orders) => {
      const filtered = orders.filter((item) => item.orderId !== entry.orderId);
      const updated = [entry, ...filtered].slice(0, 12);
      this.saveRecentOrders(updated);
      return updated;
    });
  }

  private markOrderSuccess(orderId: string): void {
    this.recentOrdersState.update((orders) => {
      const updated = orders.map((item) =>
        item.orderId === orderId ? { ...item, status: 'SUCCESS' } : item,
      );
      this.saveRecentOrders(updated);
      return updated;
    });
  }

  private restoreRecentOrders(): RecentOrderRecord[] {
    try {
      const raw = sessionStorage.getItem(RECENT_ORDERS_KEY);
      return raw ? (JSON.parse(raw) as RecentOrderRecord[]) : [];
    } catch {
      return [];
    }
  }

  private saveRecentOrders(orders: RecentOrderRecord[]): void {
    try {
      sessionStorage.setItem(RECENT_ORDERS_KEY, JSON.stringify(orders));
    } catch {
      // Ignore storage access errors
    }
  }
}
