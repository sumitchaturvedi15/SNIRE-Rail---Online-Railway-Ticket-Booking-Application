export interface Payment {
  paymentId?: number;
  razorpayPaymentId?: string;
  reservationId: number;
  amount: number;
  orderId: string;
  paymentStatus: string;
  bookingCategory?: 'REGULAR' | 'TATKAL' | string;
}

export interface PaymentRequest {
  reservationId: number;
  amount: number;
  bookingCategory?: 'REGULAR' | 'TATKAL' | string;
}

export interface PaymentOrderResponse {
  id: string;
  amount: number;
  currency: string;
  receipt: string;
  status: string;
  keyId?: string;
}

export interface PaymentSuccessRequest {
  orderId: string;
  paymentId: string;
  razorpaySignature?: string;
}

export interface RecentOrderRecord {
  orderId: string;
  reservationId: number;
  pnrNumber?: string;
  amount: number;
  createdAt: string;
  status: string;
}
