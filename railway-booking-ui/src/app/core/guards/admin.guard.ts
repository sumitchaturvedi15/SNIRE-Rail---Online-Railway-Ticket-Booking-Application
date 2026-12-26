import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthApiService } from '../../services/auth-api.service';
import { ToastService } from '../services/toast.service';

export const adminGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthApiService);
  const router = inject(Router);
  const toast = inject(ToastService);

  if (!auth.isLoggedIn()) {
    return router.createUrlTree(['/login'], {
      queryParams: state.url ? { returnUrl: state.url } : undefined,
    });
  }

  if (auth.isAdmin()) {
    return true;
  }

  toast.warning('Admin Only', 'This section requires an ADMIN role.');
  return router.createUrlTree(['/trains']);
};
