import { CurrencyPipe } from '@angular/common';
import { Component, NgZone, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { environment } from '../../../../environments/environment';
import { ToastService } from '../../../core/services/toast.service';
import { extractApiError } from '../../../core/utils/error-message.util';
import { PaymentOrderResponse } from '../../../models/payment.model';
import { Reservation } from '../../../models/reservation.model';
import { AuthApiService } from '../../../services/auth-api.service';
import { PaymentApiService } from '../../../services/payment-api.service';

interface RazorpayInstance {
  open(): void;
  on?(event: string, cb: (resp: { error?: { description?: string } }) => void): void;
}

interface RazorpayWindow extends Window {
  Razorpay?: new (options: Record<string, unknown>) => RazorpayInstance;
}

@Component({
  selector: 'app-payment-modal',
  imports: [CurrencyPipe],
  templateUrl: './payment-modal.component.html',
  styleUrl: './payment-modal.component.css',
})
export class PaymentModalComponent implements OnInit {
  private readonly paymentApi = inject(PaymentApiService);
  private readonly auth = inject(AuthApiService);
  private readonly toast = inject(ToastService);
  private readonly ngZone = inject(NgZone);

  readonly reservation = input.required<Reservation>();
  readonly amount = input.required<number>();
  readonly bookingCategory = input<'REGULAR' | 'TATKAL'>('REGULAR');
  readonly closed = output<void>();
  readonly paid = output<void>();

  readonly loadingOrder = signal(true);
  readonly processingPayment = signal(false);
  readonly errorMessage = signal('');
  readonly order = signal<PaymentOrderResponse | null>(null);
  readonly paymentResultId = signal('');
  readonly confirmed = signal(false);

  readonly isSyntheticOrder = computed(() => {
    const id = this.order()?.id ?? '';
    return id.startsWith('order_rzp_');
  });

  readonly allowDemoPayment = environment.enableDemoPayments;

  ngOnInit(): void {
    this.initializeOrder();
  }

  initializeOrder(): void {
    const res = this.reservation();
    if (!res.reservationId) {
      this.errorMessage.set('Reservation ID is missing.');
      this.loadingOrder.set(false);
      return;
    }

    this.loadingOrder.set(true);
    this.errorMessage.set('');

    this.paymentApi
      .createOrder(
        {
          reservationId: res.reservationId,
          amount: this.amount(),
          bookingCategory: this.bookingCategory(),
        },
        res.pnrNumber,
      )
      .subscribe({
        next: (createdOrder) => {
          this.order.set(createdOrder);
          this.loadingOrder.set(false);
        },
        error: (err) => {
          this.loadingOrder.set(false);
          this.errorMessage.set(extractApiError(err).message);
        },
      });
  }

  async launchRazorpayCheckout(): Promise<void> {
    const currentOrder = this.order();
    if (!currentOrder || this.processingPayment()) {
      return;
    }

    this.processingPayment.set(true);
    this.errorMessage.set('');

    const loaded = await this.paymentApi.loadRazorpayCheckoutScript();
    const RazorpayCtor = (window as RazorpayWindow).Razorpay;

    if (!loaded || !RazorpayCtor) {
      this.processingPayment.set(false);
      this.errorMessage.set(
        'Could not load Razorpay Checkout script. Use Instant Test Payment below.',
      );
      return;
    }

    const res = this.reservation();
    const publicKey = currentOrder.keyId || environment.razorpayKey;
    if (!publicKey) {
      this.processingPayment.set(false);
      this.errorMessage.set('Razorpay public key is missing from order response.');
      return;
    }

    const rzp = new RazorpayCtor({
      key: publicKey,
      amount: currentOrder.amount,
      currency: currentOrder.currency || 'INR',
      name: 'SNIRE Railway Ticket Booking',
      description: `PNR ${res.pnrNumber ?? res.reservationId}`,
      order_id: currentOrder.id,
      prefill: {
        name: res.passengerName || this.auth.username(),
      },
      theme: {
        color: '#1e3a8a',
      },
      handler: (response: { razorpay_payment_id?: string; razorpay_signature?: string }) => {
        this.ngZone.run(() => {
          const paymentId = response.razorpay_payment_id || `pay_rzp_${Date.now()}`;
          this.completePaymentOnBackend(currentOrder.id, paymentId, response.razorpay_signature);
        });
      },
      modal: {
        ondismiss: () => {
          this.ngZone.run(() => {
            this.processingPayment.set(false);
          });
        },
      },
    });

    rzp.on?.('payment.failed', (resp) => {
      this.ngZone.run(() => {
        this.processingPayment.set(false);
        this.errorMessage.set(
          resp?.error?.description || 'Razorpay payment failed. Try Instant Test Payment instead.',
        );
      });
    });

    rzp.open();
  }

  completeInstantTestPayment(): void {
    const currentOrder = this.order();
    if (!currentOrder || this.processingPayment()) {
      return;
    }
    this.processingPayment.set(true);
    this.errorMessage.set('');
    const testPaymentId = `pay_test_${Date.now()}`;
    this.completePaymentOnBackend(currentOrder.id, testPaymentId);
  }

  private completePaymentOnBackend(
    orderId: string,
    paymentId: string,
    razorpaySignature?: string,
  ): void {
    this.paymentApi.paymentSuccess({ orderId, paymentId, razorpaySignature }).subscribe({
      next: (message) => {
        this.processingPayment.set(false);
        if (message.toLowerCase().includes('not found')) {
          this.errorMessage.set(message);
          return;
        }
        this.paymentResultId.set(paymentId);
        this.confirmed.set(true);
        this.paid.emit();
        this.toast.success('Payment Confirmed', 'Your reservation status is now CONFIRMED.');
      },
      error: (err) => {
        this.processingPayment.set(false);
        this.errorMessage.set(extractApiError(err).message);
      },
    });
  }
}

