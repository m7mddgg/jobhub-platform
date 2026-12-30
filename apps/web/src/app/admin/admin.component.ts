import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize, Subscription } from 'rxjs';
import { JobService, JobWrite } from '../service/job.service';
import { Job } from '../service/job.model';
import { ApplicationService, JobApplication } from '../service/application.service';

function emptyJob(): JobWrite {
  return {title: '', company: '', description: '', requiredSkills: '', salary: null, location: '', jobType: ''};
}

@Component({
  imports: [CommonModule, FormsModule],
  changeDetection: ChangeDetectionStrategy.Eager,
  selector: 'app-admin',
  templateUrl: './admin.component.html',
  styleUrls: ['./admin.component.css']
})
export class AdminComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);
  private readonly jobService = inject(JobService);
  private readonly applicationService = inject(ApplicationService);
  private applicantsRequest?: Subscription;

  jobs: Job[] = [];
  applications: JobApplication[] = [];
  selectedJobId: number | null = null;
  job: JobWrite & {id?: number} = emptyJob();
  message = '';
  errorMessage = '';
  loadingJobs = false;
  jobsFailed = false;
  loadingApplicants = false;
  applicantsFailed = false;
  savingJob = false;
  closingId: number | null = null;
  updatingStatus = false;
  statusError = '';

  ngOnInit(): void {
    this.getAllJobs();
  }

  getAllJobs(): void {
    if (this.loadingJobs) return;
    this.loadingJobs = true;
    this.jobsFailed = false;
    this.jobService.getAllJobs().pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loadingJobs = false)
    ).subscribe({
      next: data => this.jobs = data,
      error: () => this.jobsFailed = true
    });
  }

  get busy(): boolean {
    return this.savingJob || this.closingId !== null || this.updatingStatus;
  }

  get invalidSalary(): boolean {
    const salary = this.job.salary;
    return salary !== null && (salary < 0 || salary > 9999999999.99 || Number(salary.toFixed(2)) !== salary);
  }

  saveJob(): void {
    if (this.busy || this.loadingJobs || this.jobsFailed) return;
    this.message = '';
    this.errorMessage = '';
    const {id, ...details} = this.job;
    if (!details.title.trim() || !details.company.trim() || !details.description.trim() || !details.jobType) {
      this.errorMessage = 'Enter a title, company, description and job type.';
      return;
    }
    if (this.invalidSalary) return;
    this.savingJob = true;
    const request = id ? this.jobService.updateJob(id, details) : this.jobService.createJob(details);
    request.pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.savingJob = false)
    ).subscribe({
      next: saved => {
        this.jobs = id ? this.jobs.map(row => row.id === id ? saved : row) : [saved, ...this.jobs];
        this.message = id ? 'Job updated successfully.' : 'Job created successfully.';
        this.resetJobForm();
      },
      error: error => {
        if (id && error.status === 404) this.removeListing(id);
        this.errorMessage = error.status === 404 ? 'This job is no longer available.' : 'Unable to save the job. Check the details and try again.';
      }
    });
  }

  editJob({id, title, company, description, requiredSkills, salary, location, jobType}: Job): void {
    if (this.busy) return;
    this.message = this.errorMessage = '';
    this.job = {id, title, company, description, requiredSkills, salary, location, jobType};
  }

  resetJobForm(): void {
    this.job = emptyJob();
  }

  closeJob(id: number): void {
    if (this.busy) return;
    this.message = this.errorMessage = '';
    this.closingId = id;
    this.jobService.deleteJob(id).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.closingId = null)
    ).subscribe({
      next: () => {
        this.removeListing(id);
        this.message = 'Job closed. Existing applications are still in each applicant’s history.';
      },
      error: error => {
        if (error.status === 404) this.removeListing(id);
        this.errorMessage = error.status === 404 ? 'This job is already unavailable.' : 'Unable to close this job. Try again.';
      }
    });
  }

  private removeListing(id: number): void {
    this.jobs = this.jobs.filter(row => row.id !== id);
    if (this.job.id === id) this.resetJobForm();
    if (this.selectedJobId === id) {
      this.applicantsRequest?.unsubscribe();
      this.selectedJobId = null;
      this.applications = [];
      this.applicantsFailed = false;
      this.statusError = '';
    }
  }

  getApplicationsByJobId(jobId: number): void {
    if (this.busy) return;
    this.applicantsRequest?.unsubscribe();
    this.selectedJobId = jobId;
    this.applications = [];
    this.statusError = '';
    this.applicantsFailed = false;
    this.loadingApplicants = true;
    this.applicantsRequest = this.applicationService.getAllApplicationsByJobId(jobId).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loadingApplicants = false)
    ).subscribe({
      next: rows => this.applications = rows,
      error: () => this.applicantsFailed = true
    });
  }

  updateApplicationStatus(id: number, status: JobApplication['status']): void {
    const row = this.applications.find(item => item.id === id && item.jobId === this.selectedJobId);
    if (this.busy || !row || row.status === status) return;
    this.statusError = '';
    this.updatingStatus = true;
    this.applicationService.patchApplication(id, {status}).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.updatingStatus = false)
    ).subscribe({
      next: updated => {
        this.applications = this.applications.map(item => item.id === id ? updated : item);
      },
      error: () => this.statusError = 'Unable to update this application. Try again.'
    });
  }

  getApplicationsCount(status: JobApplication['status']): number {
    return this.applications.filter(application => application.status === status).length;
  }
}

