import { API } from './api';
import { Job, RemoteFeed } from './job.model';
import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';

export type JobWrite = Omit<Job, 'id'>;

@Injectable({
  providedIn: 'root'
})
export class JobService {

  constructor(private http: HttpClient) { }

  getAllJobs() {
    return this.http.get<Job[]>(API + '/jobs');
  }

  getRemoteJobs() {
    return this.http.get<RemoteFeed>(API + '/jobs/external');
  }

  createJob(job: JobWrite) {
    return this.http.post<Job>(API + '/jobs', job);
  }

  updateJob(id: number, job: JobWrite) {
    return this.http.put<Job>(API + '/jobs/' + id, job);
  }

  patchJob(id: number, job: Partial<JobWrite>) {
    return this.http.patch<Job>(API + '/jobs/' + id, job);
  }

  deleteJob(id: number) {
    return this.http.delete<void>(API + '/jobs/' + id);
  }

}


