import { API } from './api';
import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { map, Observable, switchMap } from 'rxjs';
import { AuthService } from './auth.service';

export interface ProfileFields {
  firstName: string;
  lastName: string;
  phone: string | null;
  specialization: string | null;
  skills: string | null;
  experience: string | null;
}

export interface Registration extends ProfileFields {
  email: string;
  password: string;
}

export interface UserProfile extends ProfileFields {
  readonly id: number;
  readonly role: 'USER' | 'ADMIN';
  readonly email: string;
}

@Injectable({ providedIn: 'root' })
export class UserService {
  private readonly api = API;
  private readonly me = this.api + '/users/me';

  private readonly auth = inject(AuthService);

  constructor(private http: HttpClient) {}

  // Answers true when the account waits for a link in an email.
  register(data: Registration): Observable<boolean> {
    // The session check also waits for a sleeping server to wake up.
    return this.auth.restore().pipe(
      switchMap(() => this.http.post<void>(this.api + '/auth/register', data, {observe: 'response'})),
      map(response => response.status === 202));
  }

  confirmEmail(token: string): Observable<void> {
    return this.auth.restore().pipe(
      switchMap(() => this.http.post<void>(this.api + '/auth/confirm-email', {token})));
  }

  getProfile(): Observable<UserProfile> {
    return this.http.get<UserProfile>(this.me);
  }

  updateProfile(fields: ProfileFields): Observable<UserProfile> {
    const { firstName, lastName, phone, specialization, skills, experience } = fields;
    return this.http.put<UserProfile>(this.me, {
      firstName: firstName.trim(), lastName: lastName.trim(), phone, specialization, skills, experience
    });
  }

  uploadCv(file: File): Observable<void> {
    return this.http.put<void>(this.me + '/cv', file, {
      headers: { 'Content-Type': 'application/pdf' }
    });
  }

  downloadCv(): Observable<Blob> {
    return this.http.get(this.me + '/cv', { responseType: 'blob' });
  }
}

