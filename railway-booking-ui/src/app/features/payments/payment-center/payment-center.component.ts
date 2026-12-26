import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { extractApiError } from '../../../core/utils/error-message.util';
import { Payment } from '../../../models/payment.model';
import { PaymentApiService } from '../../../services/payment-api.service';

@Component({
  selector: 'app-payment-center',
  imports: [FormsModule, CurrencyPipe, DatePipe, RouterLink],
  templateUrl: './payment-center.component.html',
  styleUrl: './payment-center.component.css',
})
export class PaymentCenterComponent {
  readonly paymentApi = inject(PaymentApiService);

  readonly orderIdInput = signal('');
  readonly reservationIdInput = signal('');
  readonly reservationCategory = signal<'' | 'REGULAR' | 'TATKAL'>('');
  readonly loading = signal(false);
  readonly errorMessage = signal('');
  readonly notFound = signal(false);
  readonly paymentRecord = signal<Payment | null>(null);
  readonly reservationPayments = signal<Payment[]>([]);

  lookupOrder(orderId?: string): void {
    const id = (orderId ?? this.orderIdInput()).trim();
    if (!id) {
      return;
    }

    this.orderIdInput.set(id);
    this.loading.set(true);
    this.errorMessage.set('');
    this.notFound.set(false);
    this.paymentRecord.set(null);
    this.reservationPayments.set([]);

    this.paymentApi.getPaymentStatus(id).subscribe({
      next: (record) => {
        this.loading.set(false);
        if (!record) {
          this.notFound.set(true);
          return;
        }
        this.paymentRecord.set(record);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(extractApiError(err).message);
      },
    });
  }

  lookupByReservation(): void {
    const raw = this.reservationIdInput().trim();
    const resId = Number(raw);
    if (!raw || !Number.isFinite(resId) || resId <= 0) {
      this.errorMessage.set('Enter a valid numeric Reservation ID.');
      return;
    }

    this.loading.set(true);
    this.errorMessage.set('');
    this.notFound.set(false);
    this.paymentRecord.set(null);
    this.reservationPayments.set([]);

    const cat = this.reservationCategory();
    this.paymentApi.getPaymentsByReservation(resId, cat || undefined).subscribe({
      next: (list) => {
        this.loading.set(false);
        if (!list || list.length === 0) {
          this.notFound.set(true);
          return;
        }
        this.reservationPayments.set(list);
        this.paymentRecord.set(list[0]);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(extractApiError(err).message);
      },
    });
  }

  statusBadgeClass(status?: string): string {
    const s = (status || '').toUpperCase();
    if (s === 'SUCCESS') return 'badge badge-confirmed';
    if (s === 'REFUND_INITIATED' || s === 'REFUNDED') return 'badge badge-rac';
    if (s === 'CANCELLED' || s === 'FAILED') return 'badge badge-cancelled';
    return 'badge badge-pending';
  }
}
