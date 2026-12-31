import { API } from './api';
import { RemoteFeed } from './job.model';
import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';

@Injectable({
  providedIn: 'root'
})
export class JobService {

  constructor(private http: HttpClient) { }

  getRemoteJobs() {
    return this.http.get<RemoteFeed>(API + '/jobs/external');
  }
}
