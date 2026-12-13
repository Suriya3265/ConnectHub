import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

export const authGuard: CanActivateFn = () => {
  const router = inject(Router);
  return inject(AuthService).user() ? true : router.parseUrl('/login');
};

export const guestGuard: CanActivateFn = () => {
  const router = inject(Router);
  return inject(AuthService).user() ? router.parseUrl('/home') : true;
};
