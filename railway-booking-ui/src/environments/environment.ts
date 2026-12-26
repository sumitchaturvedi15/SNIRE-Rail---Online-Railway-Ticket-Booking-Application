export const environment = {
  production: false,
  gatewayUrl: '',
  services: {
    auth: '/api/auth',
    user: '/api/user',
    train: '/api/train',
    reservation: '/api/reservation',
    payment: '/api/payment',
    tatkal: '/api/tatkal',
  },
  // Public Razorpay Key ID is returned dynamically by PaymentService (/payment/create-order).
  // Never place a Razorpay secret key in frontend files.
  razorpayKey: '',
  enableDemoPayments: true,
};

