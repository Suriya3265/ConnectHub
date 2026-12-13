import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { AuthService } from './auth.service';
import { apiBaseUrl } from './runtime-config';

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const token = inject(AuthService).token;
  const isApiRequest = request.url.startsWith('/api/');
  if (!isApiRequest) {
    return next(request);
  }

  const baseUrl = apiBaseUrl();
  const url = baseUrl ? `${baseUrl}${request.url}` : request.url;
  let apiRequest = request.clone({ url });
  if (token) {
    apiRequest = apiRequest.clone({ setHeaders: { Authorization: `Bearer ${token}` } });
  }
  return next(apiRequest);
};
