import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { AppModule } from '../app.module';
import { ProfileComponent } from './profile.component';

describe('ProfileComponent', () => {
  const me = 'http://localhost:8080/api/users/me';
  const account = {
    id: 47, role: 'USER', email: 'owner@example.com', firstName: 'Sara', lastName: 'Ali',
    phone: null, specialization: null, skills: 'Java', experience: null
  };
  let http: HttpTestingController;
  let fixture: ComponentFixture<ProfileComponent>;
  let component: ProfileComponent;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [AppModule],
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ProfileComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    http.expectOne({ method: 'GET', url: me }).flush({ ...account });
    fixture.detectChanges();
  });

  afterEach(() => http.verify());

  it('shows the signed-in profile and reflects the saved response', () => {
    expect(fixture.nativeElement.querySelector('.profile-email').textContent).toContain(account.email);
    component.profile!.firstName = '  Sarah  ';
    component.updateProfile();
    http.expectOne('http://localhost:8080/api/auth/csrf').flush({token: 'csrf'});
    const request = http.expectOne({ method: 'PUT', url: me });
    expect(request.request.body.firstName).toBe('Sarah');
    expect(request.request.body.id).toBeUndefined();
    request.flush({ ...account, firstName: 'Sarah' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.profile-info h2').textContent).toContain('Sarah Ali');
    expect(fixture.nativeElement.querySelector('form [role="status"]').textContent).toContain('saved');
  });

  it('asks for a phone number before it saves', async () => {
    await fixture.whenStable();
    const dom = fixture.nativeElement as HTMLElement;
    dom.querySelector<HTMLButtonElement>('form button[type=submit]')!.click();
    fixture.detectChanges();
    expect([...dom.querySelectorAll('app-required small')].map(item => item.textContent)).toEqual(['This field is required.']);
    http.expectNone('http://localhost:8080/api/auth/csrf');
  });

  it('shows the account role on the profile badge', () => {
    const badge = fixture.nativeElement.querySelector('.profile-badge');
    expect(badge.textContent.trim()).toBe('JobHub Member');
    component.profile = { ...account, role: 'ADMIN' };
    fixture.detectChanges();
    expect(badge.textContent.trim()).toBe('Administrator');
  });

  it('uploads a PDF under the current account and clears the selection', () => {
    const file = new File(['%PDF-1.7'], 'technical-resume-2026.pdf', { type: 'application/pdf' });
    component.selectedFile = file;
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('#cvName').textContent).toBe(file.name);
    component.uploadCv(fixture.nativeElement.querySelector('#cvFile'));
    http.expectOne('http://localhost:8080/api/auth/csrf').flush({token: 'csrf'});
    const request = http.expectOne({ method: 'PUT', url: me + '/cv' });
    expect(request.request.headers.get('Content-Type')).toBe('application/pdf');
    expect(request.request.body).toBe(file);
    request.flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.upload-area [role="status"]').textContent).toContain('uploaded');
    expect(fixture.nativeElement.querySelector('#cvName').textContent).toBe('');
    expect(component.selectedFile).toBeNull();
  });

  it('does not submit oversized files or unexpected file types', () => {
    const input = fixture.nativeElement.querySelector('#cvFile');
    component.selectedFile = new File(['text'], 'cv.txt', { type: 'text/plain' });
    component.uploadCv(input);
    component.selectedFile = new File([new Uint8Array(2 * 1024 * 1024 + 1)], 'large.pdf', { type: 'application/pdf' });
    component.uploadCv(input);
    http.expectNone(me + '/cv');
    expect(component.errorMessage).toContain('2 MB');
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.upload-area [role="alert"]').textContent).toContain('2 MB');
  });

  it('shows an empty CV state when the current account has no file', () => {
    component.downloadCv();
    http.expectOne(me + '/cv').flush(null, { status: 404, statusText: 'Not Found' });
    expect(component.errorMessage).toContain('not uploaded');
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.download-area [role="alert"]').textContent).toContain('not uploaded');
  });
});

