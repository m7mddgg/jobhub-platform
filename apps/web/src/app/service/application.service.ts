import { API } from './api';
import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';

export interface HistoryItem {
  id: number;
  userId: number;
  jobId: number;
  status: 'PENDING' | 'ACCEPTED' | 'REJECTED';
  appliedAt: string;
  jobTitle: string | null;
  company: string | null;
}

@Injectable({ providedIn: 'root' })
export class ApplicationService {
  private readonly url = API + '/applications';

  constructor(private http: HttpClient) {}

  getMyApplications() {
    return this.http.get<HistoryItem[]>(this.url + '/me');
  }
}
