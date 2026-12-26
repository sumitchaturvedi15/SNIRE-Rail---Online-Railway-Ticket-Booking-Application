import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { AuthApiService } from '../../services/auth-api.service';
import { ToastService } from '../services/toast.service';
import { extractApiError } from '../utils/error-message.util';

export const errorInterceptor: HttpInterceptorFn = (req, next) => {
  const authService = inject(AuthApiService);
  const toast = inject(ToastService);

  return next(req).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse) {
        const isLoginRequest = req.url.includes('/auth/login');

        if (error.status === 401 && !isLoginRequest) {
          toast.warning('Session Expired', 'Please sign in again to continue.');
          authService.logout(true);
        } else if (error.status === 403) {
          toast.error('Access Restricted', extractApiError(error).message);
        } else if (error.status === 0 || error.status === 502 || error.status === 504) {
          toast.error('Gateway Unreachable', extractApiError(error).message);
        }
      }

      return throwError(() => error);
    }),
  );
};
