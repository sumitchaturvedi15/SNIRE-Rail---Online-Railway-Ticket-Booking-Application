import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { App } from './app';
import { routes } from './app.routes';
import { ThemeService } from './core/services/theme.service';
import { TrainExplorerComponent } from './features/trains/train-explorer/train-explorer.component';
import { TrainStatusComponent } from './features/live-status/train-status/train-status.component';
import { EticketComponent } from './shared/components/eticket/eticket.component';

function makeFakeJwt(sub: string, role: string): string {
  const header = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
  const exp = Math.floor(Date.now() / 1000) + 3600;
  const payload = btoa(JSON.stringify({ sub, role, exp }));
  return `${header}.${payload}.signature`;
}

describe('App', () => {
  beforeEach(async () => {
    localStorage.clear();
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter(routes), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
  });

  afterEach(() => {
    localStorage.clear();
  });

  it('should create the app shell', () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('should show SNIRE login page with Sign In and Register options on initial load', async () => {
    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    await router.navigateByUrl('/');
    await fixture.whenStable();
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    const text = el.textContent ?? '';
    expect(router.url).toBe('/login');
    expect(text).toContain('SNIRE');
    expect(text).toContain('Smart Network for Indian Railway Experience');
    expect(text).toContain('Sign In');
    expect(text).toContain('Register');

    const registerTab = Array.from(el.querySelectorAll('button[role="tab"]')).find((btn) =>
      btn.textContent?.includes('Register'),
    ) as HTMLButtonElement | undefined;
    expect(registerTab).toBeTruthy();
    registerTab?.click();
    fixture.detectChanges();

    const registerText = el.textContent ?? '';
    expect(registerText).toContain('Register & Sign In');
    expect(registerText).toContain('Passenger (USER)');
    expect(registerText).toContain('Admin (ADMIN)');
  });

  it('should block USER from /admin, allow USER to /tatkal and /live-status, and allow ADMIN into /admin', async () => {
    const userToken = makeFakeJwt('passenger_one', 'USER');
    localStorage.setItem('railway_booking_jwt', userToken);

    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter(routes), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    const httpMock = TestBed.inject(HttpTestingController);

    await router.navigateByUrl('/admin');
    await fixture.whenStable();
    httpMock.match(() => true).forEach((req) => req.flush([]));
    expect(router.url).toBe('/trains');

    await router.navigateByUrl('/tatkal');
    await fixture.whenStable();
    httpMock.match(() => true).forEach((req) => req.flush([]));
    expect(router.url).toBe('/tatkal');

    await router.navigateByUrl('/live-status');
    await fixture.whenStable();
    httpMock.match(() => true).forEach((req) => req.flush([]));
    expect(router.url).toBe('/live-status');

    // Now simulate ADMIN token
    localStorage.setItem('railway_booking_jwt', makeFakeJwt('admin_one', 'ADMIN'));
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter(routes), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    const adminFixture = TestBed.createComponent(App);
    const adminRouter = TestBed.inject(Router);
    const adminHttpMock = TestBed.inject(HttpTestingController);

    await adminRouter.navigateByUrl('/admin');
    await adminFixture.whenStable();
    adminHttpMock.match(() => true).forEach((req) => req.flush([]));
    expect(adminRouter.url).toBe('/admin');
  });

  it('ThemeService should toggle between light and dark themes and persist choice', () => {
    localStorage.removeItem('snire_theme');
    const themeService = TestBed.inject(ThemeService);
    expect(themeService.theme()).toBe('light');
    expect(themeService.isDark()).toBe(false);

    themeService.toggleTheme();
    TestBed.flushEffects();
    expect(themeService.theme()).toBe('dark');
    expect(themeService.isDark()).toBe(true);
    expect(localStorage.getItem('snire_theme')).toBe('dark');

    themeService.setTheme('light');
    TestBed.flushEffects();
    expect(themeService.theme()).toBe('light');
  });

  it('Login page should provide explicit Light and Dark segmented toggle buttons', async () => {
    localStorage.setItem('snire_theme', 'dark');
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter(routes), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    const fixture = TestBed.createComponent(App);
    const router = TestBed.inject(Router);
    await router.navigateByUrl('/login');
    await fixture.whenStable();
    fixture.detectChanges();

    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
    const el = fixture.nativeElement as HTMLElement;
    const buttons = Array.from(el.querySelectorAll('.theme-seg-btn')) as HTMLButtonElement[];
    const lightBtn = buttons.find((b) => b.textContent?.includes('Light'));
    const darkBtn = buttons.find((b) => b.textContent?.includes('Dark'));
    expect(lightBtn).toBeTruthy();
    expect(darkBtn).toBeTruthy();

    lightBtn?.click();
    TestBed.flushEffects();
    fixture.detectChanges();
    expect(document.documentElement.getAttribute('data-theme')).toBe('light');
    expect(localStorage.getItem('snire_theme')).toBe('light');

    darkBtn?.click();
    TestBed.flushEffects();
    fixture.detectChanges();
    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
  });

  it('TrainStatusComponent should render Loko live telemetry and omit PF 0 for pass-through stops', () => {
    const httpMock = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(TrainStatusComponent);
    fixture.detectChanges();

    httpMock.match((req) => req.url.endsWith('/train/all')).forEach((req) => req.flush([]));

    fixture.componentInstance.search('12002');
    const statusReq = httpMock.expectOne('/api/train/status/12002');
    statusReq.flush({
      trainNumber: '12002',
      trainName: 'Shatabdi Expres',
      trainType: 'SHATABDI',
      status: 'DELAYED',
      delayMinutes: 9,
      currentStation: 'Jakhalaun',
      currentStationCode: 'JLN',
      nextStation: 'Bina Jn',
      nextStationCode: 'BINA',
      source: 'New Delhi (NDLS)',
      destination: 'Rani Kamalapati (RKMP)',
      departureTime: '06:00',
      arrivalTime: '14:40',
      percentageComplete: 73,
      platformNumber: 3,
      lastUpdated: '10 Dec 2026 12:07',
      journeyDate: '2026-12-10',
      dataSource: 'LOKO_IXIGO',
      distanceCoveredKm: 516,
      totalDistanceKm: 707,
      speedKmph: 85,
      statusNote: 'Live feed via Loko (ixigo)',
      stops: [
        {
          stationName: 'Jakhalaun',
          stationCode: 'JLN',
          scheduledTime: '11:58',
          estimatedTime: '12:07',
          distanceKm: 516,
          platformNumber: 0,
          delayMinutes: 9,
          stoppingStation: false,
          stopStatus: 'CURRENT',
        },
        {
          stationName: 'Bina Jn',
          stationCode: 'BINA',
          scheduledTime: '12:40',
          estimatedTime: '12:49',
          distanceKm: 563,
          platformNumber: 3,
          delayMinutes: 9,
          haltMinutes: 2,
          stoppingStation: true,
          stopStatus: 'UPCOMING',
        },
      ],
    });
    fixture.detectChanges();
    fixture.componentInstance.stopPolling();

    const text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('Live · Loko (ixigo)');
    expect(text).toContain('Jakhalaun');
    expect(text).toContain('85 km/h');
    expect(text).toContain('Pass-through');
    expect(text).toContain('PF 3');
    expect(text).not.toContain('PF 0');
  });

  it('TrainExplorerComponent should keep train list empty until user searches', () => {
    const httpMock = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(TrainExplorerComponent);
    fixture.detectChanges();

    httpMock
      .match((req) => req.url.endsWith('/train/all'))
      .forEach((req) =>
        req.flush([
          {
            trainNumber: '12951',
            trainName: 'Rajdhani Express',
            source: 'New Delhi',
            destination: 'Mumbai Central',
            totalSeats: 120,
            availableSeats: 48,
            fare: 2850,
          },
        ]),
      );
    fixture.detectChanges();

    expect(fixture.componentInstance.hasSearched()).toBe(false);
    expect(fixture.componentInstance.trains().length).toBe(0);
    expect(fixture.nativeElement.textContent).toContain('Search for Trains');
    expect(fixture.nativeElement.textContent).not.toContain('Rajdhani Express');
  });

  it('EticketComponent should render multiple passengers without any QR code', () => {
    const fixture = TestBed.createComponent(EticketComponent);
    fixture.componentRef.setInput('ticket', {
      pnrNumber: 'PNR900123',
      trainNumber: '12951',
      passengerName: 'Aarav Sharma (+2)',
      seatsBooked: 3,
      status: 'CONFIRMED',
      bookingType: 'GENERAL',
      coachClass: '3A',
      boardingStation: 'New Delhi',
      destinationStation: 'Mumbai Central',
      journeyDate: '2026-08-18',
      totalFare: 6420,
      passengers: [
        {
          passengerName: 'Aarav Sharma',
          age: 34,
          gender: 'MALE',
          passengerStatus: 'CONFIRMED',
          coachNumber: 'B1',
          berthNumber: '12',
          berthType: 'LB',
        },
        {
          passengerName: 'Meera Sharma',
          age: 31,
          gender: 'FEMALE',
          passengerStatus: 'CONFIRMED',
          coachNumber: 'B1',
          berthNumber: '13',
          berthType: 'MB',
        },
        {
          passengerName: 'Kabir Sharma',
          age: 10,
          gender: 'MALE',
          passengerStatus: 'CONFIRMED',
          coachNumber: 'B1',
          berthNumber: '14',
          berthType: 'UB',
        },
      ],
    });
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelectorAll('tbody tr').length).toBe(3);
    expect(el.textContent).toContain('Meera Sharma');
    expect(el.textContent).toContain('Kabir Sharma');
    expect(el.querySelector('svg')).toBeNull();
    expect(el.textContent?.toUpperCase()).not.toContain('QR VERIFY');
  });

  it('TrainExplorerComponent should display station suggestions, suggested routes, and dynamic intermediate search results', async () => {
    const httpMock = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(TrainExplorerComponent);
    fixture.detectChanges();

    httpMock.match((req) => req.url.endsWith('/train/all')).forEach((req) => req.flush([]));
    httpMock
      .match((req) => req.url.includes('/train/stations'))
      .forEach((req) =>
        req.flush([
          {
            stationName: 'Katni',
            stationCode: 'KTE',
            displayName: 'Katni (KTE)',
            trainCount: 2,
            sampleTrains: ['#11652 Singrauli Jabalpur Intercity'],
            connectedStations: ['Jabalpur (JBP)'],
          },
          {
            stationName: 'Jabalpur',
            stationCode: 'JBP',
            displayName: 'Jabalpur (JBP)',
            trainCount: 2,
            sampleTrains: ['#11448 Shaktipunj Express'],
            connectedStations: [],
          },
        ]),
      );
    httpMock
      .match((req) => req.url.includes('/train/popular-routes'))
      .forEach((req) =>
        req.flush([
          {
            source: 'Katni',
            destination: 'Jabalpur',
            trainCount: 2,
            startingFare: 125,
            sampleTrain: '#11652 Singrauli Jabalpur Intercity',
            viaNote: '2 trains available',
          },
        ]),
      );
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent ?? '';
    expect(text).toContain('Katni');
    expect(text).toContain('Jabalpur');

    fixture.componentInstance.searchForm.patchValue({ source: 'Katni', destination: 'Jabalpur' });
    fixture.componentInstance.searchByRoute();

    const searchReq = httpMock.expectOne((req) => req.url.includes('/train/search'));
    searchReq.flush([
      {
        trainNumber: '11652',
        trainName: 'Singrauli Jabalpur Intercity',
        source: 'Singrauli (SGRL)',
        destination: 'Jabalpur (JBP)',
        matchedSource: 'Katni',
        matchedDestination: 'Jabalpur (JBP)',
        totalSeats: 420,
        availableSeats: 145,
        fare: 260,
        baseSegmentFare: 104,
        dynamicFare: 125,
        dynamicMultiplier: 1.2,
        pricingTier: 'HIGH_DEMAND',
        pricingReason: '65% occupancy • +20% dynamic flexi-fare • Segment: Katni -> Jabalpur',
      },
      {
        trainNumber: '11448',
        trainName: 'Shaktipunj Express',
        source: 'Dhanbad (DHN)',
        destination: 'Jabalpur (JBP)',
        matchedSource: 'Katni',
        matchedDestination: 'Jabalpur (JBP)',
        totalSeats: 640,
        availableSeats: 88,
        fare: 480,
        baseSegmentFare: 120,
        dynamicFare: 168,
        dynamicMultiplier: 1.4,
        pricingTier: 'PEAK_SURGE',
        pricingReason: '86% occupancy • +40% dynamic flexi-fare • Segment: Katni -> Jabalpur',
      },
    ]);
    fixture.detectChanges();

    const resultText = fixture.nativeElement.textContent ?? '';
    expect(resultText).toContain('Singrauli Jabalpur Intercity');
    expect(resultText).toContain('Shaktipunj Express');
    expect(resultText).toContain('Dynamic +20%');
    expect(resultText).toContain('Dynamic +40%');
  });
});
