import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { authInterceptor } from '../core/interceptors/auth.interceptor';
import { AuthApiService } from './auth-api.service';
import { PaymentApiService } from './payment-api.service';
import { ReservationApiService } from './reservation-api.service';
import { TatkalApiService } from './tatkal-api.service';
import { TrainApiService } from './train-api.service';
import { UserApiService } from './user-api.service';

function makeFakeJwt(sub: string, role: string): string {
  const header = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
  const exp = Math.floor(Date.now() / 1000) + 3600;
  const payload = btoa(JSON.stringify({ sub, role, exp }));
  return `${header}.${payload}.signature`;
}

describe('Service-wise API Layer', () => {
  let httpMock: HttpTestingController;
  let authApi: AuthApiService;
  let userApi: UserApiService;
  let trainApi: TrainApiService;
  let reservationApi: ReservationApiService;
  let paymentApi: PaymentApiService;
  let tatkalApi: TatkalApiService;

  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();

    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });

    httpMock = TestBed.inject(HttpTestingController);
    authApi = TestBed.inject(AuthApiService);
    userApi = TestBed.inject(UserApiService);
    trainApi = TestBed.inject(TrainApiService);
    reservationApi = TestBed.inject(ReservationApiService);
    paymentApi = TestBed.inject(PaymentApiService);
    tatkalApi = TestBed.inject(TatkalApiService);
  });

  afterEach(() => {
    httpMock.verify();
    localStorage.clear();
    sessionStorage.clear();
  });

  it('AuthApiService should login, decode JWT role, and attach Bearer token on protected calls', () => {
    const fakeToken = makeFakeJwt('admin_user', 'ROLE_ADMIN');

    authApi.login({ userNameEmail: 'admin_user', password: 'secret' }).subscribe((session) => {
      expect(session.username).toBe('admin_user');
      expect(session.role).toBe('ADMIN');
    });

    const loginReq = httpMock.expectOne('/api/auth/login');
    expect(loginReq.request.method).toBe('POST');
    expect(loginReq.request.headers.has('Authorization')).toBe(false);
    loginReq.flush(fakeToken);

    expect(authApi.isLoggedIn()).toBe(true);
    expect(authApi.isAdmin()).toBe(true);

    trainApi.getAllTrains().subscribe();
    const trainReq = httpMock.expectOne('/api/train/all');
    expect(trainReq.request.headers.get('Authorization')).toBe(`Bearer ${fakeToken}`);
    trainReq.flush([]);
  });

  it('UserApiService should register a user without Bearer token and fetch profile', () => {
    userApi
      .register({
        userName: 'alice',
        firstName: 'Alice',
        lastName: 'Verma',
        dob: '1996-05-14',
        gender: 'FEMALE',
        phoneNumber: '9876543210',
        email: 'alice@rail.in',
        password: 'pass',
        role: 'USER',
      })
      .subscribe((user) => {
        expect(user.userName).toBe('alice');
      });

    const regReq = httpMock.expectOne('/api/user/register');
    expect(regReq.request.method).toBe('POST');
    expect(regReq.request.headers.has('Authorization')).toBe(false);
    regReq.flush({ id: 1, userName: 'alice', email: 'alice@rail.in', role: 'USER' });

    userApi.getProfile().subscribe((u) => expect(u.email).toBe('alice@rail.in'));
    const profReq = httpMock.expectOne('/api/user/profile');
    expect(profReq.request.method).toBe('GET');
    profReq.flush({ id: 1, userName: 'alice', email: 'alice@rail.in', role: 'USER' });
  });

  it('TrainApiService should search trains by source and destination', () => {
    trainApi.searchTrains('Delhi', 'Mumbai').subscribe((trains) => {
      expect(trains.length).toBe(1);
      expect(trains[0].trainNumber).toBe('12951');
    });

    const req = httpMock.expectOne('/api/train/search?source=Delhi&destination=Mumbai');
    expect(req.request.method).toBe('GET');
    req.flush([
      {
        trainId: 1,
        trainNumber: '12951',
        trainName: 'Rajdhani Express',
        source: 'Delhi',
        destination: 'Mumbai',
        totalSeats: 200,
        availableSeats: 50,
        fare: 2200,
      },
    ]);
  });

  it('ReservationApiService should book ticket, track id, confirm, and cancel reservation', () => {
    reservationApi
      .bookTicket({ trainNumber: '12951', passengerName: 'Alice', seatsBooked: 2 })
      .subscribe((res) => {
        expect(res.pnrNumber).toBe('PNR1001');
        expect(res.status).toBe('PENDING_PAYMENT');
        reservationApi.trackMyReservationId(res.reservationId);
      });

    const bookReq = httpMock.expectOne('/api/reservation/book');
    expect(bookReq.request.method).toBe('POST');
    bookReq.flush({
      reservationId: 10,
      trainNumber: '12951',
      passengerName: 'Alice',
      seatsBooked: 2,
      status: 'PENDING_PAYMENT',
      pnrNumber: 'PNR1001',
    });

    expect(reservationApi.myReservationIds()).toContain(10);

    reservationApi.confirmReservation(10).subscribe((msg) => {
      expect(msg).toContain('Confirmed');
    });
    const confirmReq = httpMock.expectOne('/api/reservation/confirm/10');
    expect(confirmReq.request.method).toBe('PUT');
    confirmReq.flush('Reservation Confirmed Successfully');

    reservationApi.cancelReservation(10).subscribe((msg) => {
      expect(msg).toContain('Cancelled');
    });
    const cancelReq = httpMock.expectOne('/api/reservation/cancel/10');
    expect(cancelReq.request.method).toBe('PUT');
    cancelReq.flush('Reservation Cancelled Successfully');
  });

  it('PaymentApiService should create order, track recent order, and confirm success', () => {
    paymentApi.createOrder({ reservationId: 10, amount: 4400 }, 'PNR1001').subscribe((order) => {
      expect(order.id).toBe('order_rzp_123');
      expect(order.currency).toBe('INR');
    });

    const orderReq = httpMock.expectOne('/api/payment/create-order');
    expect(orderReq.request.method).toBe('POST');
    orderReq.flush(
      JSON.stringify({
        id: 'order_rzp_123',
        amount: 440000,
        currency: 'INR',
        receipt: 'receipt_10',
        status: 'created',
      }),
    );

    expect(paymentApi.recentOrders().length).toBe(1);
    expect(paymentApi.recentOrders()[0].status).toBe('PENDING');

    paymentApi
      .paymentSuccess({ orderId: 'order_rzp_123', paymentId: 'pay_test_999' })
      .subscribe((msg) => {
        expect(msg).toBe('Payment Successful');
      });

    const successReq = httpMock.expectOne('/api/payment/success');
    expect(successReq.request.method).toBe('POST');
    successReq.flush('Payment Successful');

    expect(paymentApi.recentOrders()[0].status).toBe('SUCCESS');

    paymentApi.getPaymentsByReservation(10, 'REGULAR').subscribe((list) => {
      expect(list.length).toBe(1);
      expect(list[0].paymentStatus).toBe('REFUND_INITIATED');
    });
    const resPayReq = httpMock.expectOne('/api/payment/reservation/10?category=REGULAR');
    expect(resPayReq.request.method).toBe('GET');
    resPayReq.flush([
      {
        paymentId: 1,
        reservationId: 10,
        orderId: 'order_rzp_123',
        amount: 4400,
        paymentStatus: 'REFUND_INITIATED',
        bookingCategory: 'REGULAR',
      },
    ]);

    trainApi.getMessagingStatus().subscribe((ms) => {
      expect(ms.exchange).toBe('snire.railway.exchange');
      expect(ms.recentEventCount).toBe(1);
    });
    const msgReq = httpMock.expectOne('/api/train/messaging-status');
    expect(msgReq.request.method).toBe('GET');
    msgReq.flush({
      brokerEnabled: true,
      exchange: 'snire.railway.exchange',
      deadLetterExchange: 'snire.railway.dlx',
      deadLetterQueue: 'snire.railway.dlq',
      trainQueue: 'snire.train.demand-events.queue',
      activeTrainVelocities: { '12951': 2 },
      recentEventCount: 1,
      recentEvents: [{ eventId: 'ev-1', eventType: 'BOOKING_CREATED', trainNumber: '12951' }],
    });
  });

  it('TatkalApiService, CoachMap, LiveStatus, and MasterList APIs should call expected gateway endpoints', () => {
    tatkalApi.getWindowStatus('12951', '2026-12-10', '3A').subscribe((ws) => {
      expect(ws.open).toBe(true);
    });
    const wsReq = httpMock.expectOne('/api/tatkal/window-status?trainNumber=12951&journeyDate=2026-12-10&coachClass=3A');
    expect(wsReq.request.method).toBe('GET');
    wsReq.flush({ open: true, statusLabel: 'OPEN', message: 'Open', coachClass: '3A', opensAt: '', closesAt: '', serverTime: '', tatkalAvailable: 10, tatkalQuota: 20 });

    tatkalApi
      .bookTatkal({
        trainNumber: '12951',
        passengerName: 'Rahul',
        seatsBooked: 1,
        coachClass: '3A',
        boardingStation: 'New Delhi',
        destinationStation: 'Mumbai Central',
        journeyDate: '2026-12-10',
      })
      .subscribe((res) => expect(res.pnrNumber).toBe('TKL999'));
    const tklReq = httpMock.expectOne('/api/tatkal/book');
    expect(tklReq.request.method).toBe('POST');
    tklReq.flush({ tatkalId: 1, trainNumber: '12951', passengerName: 'Rahul', seatsBooked: 1, pnrNumber: 'TKL999' });

    trainApi.getTrainStatus('12951').subscribe((st) => expect(st.status).toBe('ON_TIME'));
    const stReq = httpMock.expectOne('/api/train/status/12951');
    stReq.flush({ trainNumber: '12951', trainName: 'Mumbai Rajdhani', status: 'ON_TIME', delayMinutes: 0, currentStation: 'Kota', nextStation: 'Vadodara', source: 'New Delhi', destination: 'Mumbai Central', departureTime: '16:55', arrivalTime: '08:35', percentageComplete: 45, lastUpdated: '12:00' });

    trainApi.getTrainStatus('12002', '2026-12-10').subscribe((st) => expect(st.dataSource).toBe('LOKO_IXIGO'));
    const stDateReq = httpMock.expectOne('/api/train/status/12002?date=2026-12-10');
    stDateReq.flush({ trainNumber: '12002', trainName: 'Bhopal Shatabdi', status: 'DELAYED', delayMinutes: 9, currentStation: 'Jakhalaun', nextStation: 'Bina Jn', source: 'New Delhi (NDLS)', destination: 'Rani Kamalapati (RKMP)', departureTime: '06:00', arrivalTime: '14:40', percentageComplete: 73, lastUpdated: '12:07', dataSource: 'LOKO_IXIGO' });

    reservationApi.getCoachMap('12951', '2026-12-10', '3A').subscribe((cm) => expect(cm.coachPrefix).toBe('B'));
    const cmReq = httpMock.expectOne('/api/reservation/coach-map/12951/2026-12-10/3A');
    cmReq.flush({ trainNumber: '12951', journeyDate: '2026-12-10', coachClass: '3A', coachPrefix: 'B', berthsPerCoach: 64, baySize: 8, coachNumbers: ['B1'], berths: [], occupiedCount: 0, totalCapacity: 64 });

    userApi.addSavedPassenger({ passengerName: 'Meera', age: 65, gender: 'F', berthPreference: 'LOWER' }).subscribe((sp) => expect(sp.id).toBe(5));
    const spReq = httpMock.expectOne('/api/user/passengers');
    expect(spReq.request.method).toBe('POST');
    spReq.flush({ id: 5, passengerName: 'Meera', age: 65, gender: 'F', berthPreference: 'LOWER' });

    trainApi.getStationSuggestions('kat', '').subscribe((list) => {
      expect(list.length).toBe(1);
      expect(list[0].stationCode).toBe('KTE');
    });
    const stSugReq = httpMock.expectOne('/api/train/stations?q=kat');
    expect(stSugReq.request.method).toBe('GET');
    stSugReq.flush([
      {
        stationName: 'Katni',
        stationCode: 'KTE',
        displayName: 'Katni (KTE)',
        trainCount: 2,
        sampleTrains: ['#11652 Singrauli Jabalpur Intercity'],
        connectedStations: ['Jabalpur (JBP)'],
      },
    ]);

    trainApi.getFareQuote('11652', 'Katni', 'Jabalpur', '3A', '2026-12-10', false).subscribe((q) => {
      expect(q.dynamicMultiplier).toBe(1.2);
      expect(q.classUnitFare).toBe(262);
    });
    const qReq = httpMock.expectOne(
      '/api/train/quote?trainNumber=11652&source=Katni&destination=Jabalpur&coachClass=3A&tatkal=false&journeyDate=2026-12-10',
    );
    expect(qReq.request.method).toBe('GET');
    qReq.flush({
      trainNumber: '11652',
      trainName: 'Singrauli Jabalpur Intercity',
      boardingStation: 'Katni',
      destinationStation: 'Jabalpur (JBP)',
      coachClass: '3A',
      journeyDate: '2026-12-10',
      tatkal: false,
      segmentDistanceKm: 143,
      fullDistanceKm: 358,
      segmentDurationMinutes: 162,
      segmentDepartureTime: '08:49',
      segmentArrivalTime: '11:30',
      segmentFraction: 0.4,
      fullRouteBaseFare: 260,
      segmentBaseFare: 104,
      dynamicMultiplier: 1.2,
      occupancyPercent: 65,
      recentDemandCount: 0,
      pricingTier: 'HIGH_DEMAND',
      pricingReason: '65% occupancy • +20% dynamic flexi-fare',
      dynamicSlUnitFare: 125,
      classMultiplier: 2.1,
      classUnitFare: 262,
      tatkalSurchargePerSeat: 0,
      gstPerSeat: 13,
      convenienceFee: 30,
      perSeatEstimatedTotal: 305,
    });
  });
});
