import { API } from './api';
import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';

export interface JobApplication {
  id: number;
  userId: number;
  jobId: number;
  status: 'PENDING' | 'ACCEPTED' | 'REJECTED';
  appliedAt: string;
}

export interface HistoryItem extends JobApplication {
  jobTitle: string | null;
  company: string | null;
}

@Injectable({ providedIn: 'root' })
export class ApplicationService {
  private readonly url = API + '/applications';

  constructor(private http: HttpClient) {}

  applyApplication(jobId: number) {
    return this.http.post<JobApplication>(this.url, {jobId});
  }

  getMyApplications() {
    return this.http.get<HistoryItem[]>(this.url + '/me');
  }

  getAllApplicationsByJobId(jobId: number) {
    return this.http.get<JobApplication[]>(this.url + '/job/' + jobId);
  }

  patchApplication(id: number, update: Pick<JobApplication, 'status'>) {
    return this.http.patch<JobApplication>(this.url + '/' + id, update);
  }
}

