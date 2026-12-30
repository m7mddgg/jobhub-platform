import { AppModule } from '../app.module';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { API } from '../service/api';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { AdminComponent } from './admin.component';

describe('AdminComponent', () => {
  let component: AdminComponent;
  let fixture: ComponentFixture<AdminComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AppModule, AdminComponent],
      providers: [provideHttpClientTesting()]
    })
    .compileComponents();

    fixture = TestBed.createComponent(AdminComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('shows readable job types, locations and single item counts in the admin tables', () => {
    const http = TestBed.inject(HttpTestingController);
    http.expectOne(API + '/jobs').flush([{id: 7, title: 'Developer', company: 'Acme', jobType: 'FULL_TIME'}]);
    fixture.detectChanges();
    const dom = fixture.nativeElement;
    expect(dom.querySelector('.type-badge').textContent.trim()).toBe('Full Time');
    expect(dom.querySelector('[data-label="Location"]').textContent).toContain('Not specified');
    expect(dom.querySelector('.count-badge').textContent.trim()).toBe('1 Job');
    dom.querySelector('.btn-view').click();
    http.expectOne(API + '/applications/job/7').flush([{id: 2, userId: 3, jobId: 7, status: 'PENDING'}]);
    fixture.detectChanges();
    expect(component.selectedJobId).toBe(7);
    expect(dom.querySelectorAll('.count-badge')[1].textContent.trim()).toBe('1 Applicant');
    expect(dom.querySelector('[data-label="Status"]').textContent).toContain('PENDING');
    http.verify();
  });

  const draft = {title: 'Engineer', company: 'Acme', description: 'Build tools',
    jobType: 'FULL_TIME', requiredSkills: '', location: 'Cairo', salary: 2000.5};

  it('cancels stale applicant requests and distinguishes errors from an empty list', () => {
    const http = TestBed.inject(HttpTestingController);
    http.expectOne(API + '/jobs').flush([{...draft, id: 7}, {...draft, id: 8}]);
    component.getApplicationsByJobId(7);
    const first = http.expectOne(API + '/applications/job/7');
    component.getApplicationsByJobId(8);
    expect(first.cancelled).toBe(true);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Loading applicants');
    http.expectOne(API + '/applications/job/8').flush(null, {status: 503, statusText: 'Unavailable'});
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Unable to load applicants');
    expect(fixture.nativeElement.textContent).not.toContain('No applications yet');
    fixture.nativeElement.querySelector('.admin-section:last-of-type button').click();
    http.expectOne(API + '/applications/job/8').flush([]);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No applications yet');
    http.verify();
  });

  it('only sends one status change for a visible applicant and uses the server response', () => {
    const http = TestBed.inject(HttpTestingController);
    const row = {id: 2, userId: 3, jobId: 7, status: 'PENDING'};
    http.expectOne(API + '/jobs').flush([{...draft, id: 7}]);
    component.getApplicationsByJobId(7);
    http.expectOne(API + '/applications/job/7').flush([row]);
    component.updateApplicationStatus(99, 'REJECTED');
    component.updateApplicationStatus(2, 'ACCEPTED');
    component.updateApplicationStatus(2, 'REJECTED');
    http.expectOne(API + '/auth/csrf').flush({token: 'csrf'});
    const request = http.expectOne(API + '/applications/2');
    expect(request.request.method).toBe('PATCH');
    expect(request.request.body).toEqual({status: 'ACCEPTED'});
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('csrf');
    request.flush({...row, status: 'ACCEPTED'});
    expect(component.getApplicationsCount('ACCEPTED')).toBe(1);
    expect(component.updatingStatus).toBe(false);
    http.verify();
  });

  it('validates jobs, uses returned data and clears the editor and applicants after closing', () => {
    const http = TestBed.inject(HttpTestingController);
    http.expectOne(API + '/jobs').flush([]);
    for (const bad of [{title: ' '}, {salary: -1}, {salary: 0.001}, {salary: 10000000000}]) {
      component.job = {...draft, ...bad};
      component.saveJob();
    }
    http.expectNone(API + '/auth/csrf');
    component.job = {...draft};
    component.saveJob();
    component.saveJob();
    http.expectOne(API + '/auth/csrf').flush({token: 'csrf'});
    const post = http.expectOne(API + '/jobs');
    expect(post.request.method).toBe('POST');
    expect(post.request.withCredentials).toBe(true);
    post.flush({...draft, id: 7, createdAt: '2026-01-01'}, {status: 201, statusText: 'Created'});
    component.editJob(component.jobs[0]);
    component.job.title = 'Senior Engineer';
    component.saveJob();
    http.expectOne(API + '/auth/csrf').flush({token: 'csrf'});
    const put = http.expectOne(API + '/jobs/7');
    expect(put.request.method).toBe('PUT');
    expect(put.request.body).toEqual({...draft, title: 'Senior Engineer'});
    put.flush({...draft, id: 7, title: 'Senior Engineer'});
    expect(component.jobs[0].title).toBe('Senior Engineer');
    component.editJob(component.jobs[0]);
    component.getApplicationsByJobId(7);
    const pending = http.expectOne(API + '/applications/job/7');
    component.closeJob(7);
    http.expectOne(API + '/auth/csrf').flush({token: 'csrf'});
    const close = http.expectOne(API + '/jobs/7');
    expect(close.request.method).toBe('DELETE');
    close.flush(null, {status: 204, statusText: 'No Content'});
    expect(pending.cancelled).toBe(true);
    expect(component.jobs).toHaveLength(0);
    expect(component.job.id).toBeUndefined();
    expect(component.selectedJobId).toBeNull();
    http.verify();
  });
});

