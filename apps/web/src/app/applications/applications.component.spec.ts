import { CommonModule } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, RouterModule } from '@angular/router';
import { ApplicationsComponent } from './applications.component';

describe('ApplicationsComponent', () => {
  const url = 'http://localhost:8080/api/applications/me';
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      declarations: [ApplicationsComponent],
      imports: [CommonModule, RouterModule],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])]
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('loads the current account history without sending an owner ID', () => {
    const fixture = TestBed.createComponent(ApplicationsComponent);
    fixture.detectChanges();
    const request = http.expectOne({method: 'GET', url});
    request.flush([{id: 10, jobId: 42, jobTitle: 'Developer', company: 'Acme',
      appliedAt: '2026-06-10T11:30:00', status: 'ACCEPTED'}]);
    fixture.detectChanges();
    const table = fixture.nativeElement.querySelector('tbody');
    expect(table.textContent).toContain('Developer');
    expect(table.textContent).toContain('Acme');
    expect(table.textContent).toContain('ACCEPTED');
    expect(table.querySelector('[data-label="Status"]').textContent).toContain('ACCEPTED');
    expect(fixture.nativeElement.querySelector('.count-badge').textContent.trim()).toBe('1 Application');
    expect(fixture.componentInstance.getApplicationsCount('ACCEPTED')).toBe(1);
  });

  it('distinguishes an unavailable history from an empty account', () => {
    const fixture = TestBed.createComponent(ApplicationsComponent);
    fixture.detectChanges();
    http.expectOne(url).flush({}, {status: 503, statusText: 'Unavailable'});
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role=alert]')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('.empty-state')).toBeNull();
    fixture.nativeElement.querySelector('button').click();
    http.expectOne(url).flush([]);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.empty-state')).toBeTruthy();
  });
});
