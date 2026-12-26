import { Routes } from '@angular/router';
import { adminGuard } from './core/guards/admin.guard';
import { authGuard } from './core/guards/auth.guard';
import { guestGuard } from './core/guards/guest.guard';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    redirectTo: 'login',
  },
  {
    path: 'login',
    canActivate: [guestGuard],
    data: { initialMode: 'login' },
    loadComponent: () =>
      import('./features/auth/login/login.component').then((m) => m.LoginComponent),
  },
  {
    path: 'register',
    canActivate: [guestGuard],
    data: { initialMode: 'register' },
    loadComponent: () =>
      import('./features/auth/login/login.component').then((m) => m.LoginComponent),
  },
  {
    path: 'trains',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/trains/train-explorer/train-explorer.component').then(
        (m) => m.TrainExplorerComponent,
      ),
  },
  {
    path: 'tatkal',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/tatkal/tatkal-booking/tatkal-booking.component').then(
        (m) => m.TatkalBookingComponent,
      ),
  },
  {
    path: 'live-status',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/live-status/train-status/train-status.component').then(
        (m) => m.TrainStatusComponent,
      ),
  },
  {
    path: 'reservations',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/reservations/reservation-list/reservation-list.component').then(
        (m) => m.ReservationListComponent,
      ),
  },
  {
    path: 'payments',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/payments/payment-center/payment-center.component').then(
        (m) => m.PaymentCenterComponent,
      ),
  },
  {
    path: 'profile',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./features/profile/user-profile/user-profile.component').then(
        (m) => m.UserProfileComponent,
      ),
  },
  {
    path: 'admin',
    canActivate: [adminGuard],
    loadComponent: () =>
      import('./features/admin/admin-dashboard/admin-dashboard.component').then(
        (m) => m.AdminDashboardComponent,
      ),
  },
  {
    path: 'admin/trains',
    canActivate: [adminGuard],
    loadComponent: () =>
      import('./features/admin/train-manager/train-manager.component').then(
        (m) => m.TrainManagerComponent,
      ),
  },
  {
    path: 'admin/users',
    canActivate: [adminGuard],
    loadComponent: () =>
      import('./features/admin/user-directory/user-directory.component').then(
        (m) => m.UserDirectoryComponent,
      ),
  },
  {
    path: '**',
    redirectTo: 'login',
  },
];
