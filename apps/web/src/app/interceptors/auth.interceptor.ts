import { Injectable } from '@angular/core';
import { HttpErrorResponse, HttpEvent, HttpHandler, HttpInterceptor, HttpRequest, HttpResponse } from '@angular/common/http';
import { filter, Observable, retry, switchMap, tap, throwError, timer } from 'rxjs';
import { AuthService } from '../service/auth.service';
import { API } from '../service/api';

@Injectable()
export class AuthInterceptor implements HttpInterceptor {
  constructor(private auth: AuthService) {}

  intercept(request: HttpRequest<unknown>, next: HttpHandler): Observable<HttpEvent<unknown>> {
    if (!request.url.startsWith(API + '/')) return next.handle(request);

    const sessionId = this.auth.sessionId();
    const headers = sessionId ? request.headers.set('X-JobHub-Session', sessionId) : request.headers;
    const apiRequest = request.clone({withCredentials: true, headers});
    // A gateway can time out while the service wakes up. Never replay the actual write.
    const read = (req: HttpRequest<unknown>) => next.handle(req).pipe(
      retry({
        count: 1,
        delay: (error: HttpErrorResponse) =>
          error.status === 502 || error.status === 504 || (error.status === 0 && error.error?.name === 'TimeoutError')
            ? timer(1500)
            : throwError(() => error)
      })
    );
    const response = ['GET', 'HEAD', 'OPTIONS'].includes(request.method)
      ? read(apiRequest)
      : read(new HttpRequest('GET', API + '/auth/csrf', {withCredentials: true})).pipe(
          filter((event): event is HttpResponse<{token: string}> => event instanceof HttpResponse),
          switchMap(event => next.handle(apiRequest.clone({setHeaders: {'X-XSRF-TOKEN': event.body!.token}})))
        );

    return response.pipe(tap({
      error: (error: HttpErrorResponse) => {
        if (error.status === 401 && sessionId && sessionId === this.auth.sessionId()) this.auth.expire();
      }
    }));
  }
}
