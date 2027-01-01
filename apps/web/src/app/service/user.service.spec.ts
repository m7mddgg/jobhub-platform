import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { UserService } from './user.service';

describe('UserService', () => {
  const me = 'http://localhost:8080/api/users/me';
  let service: UserService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(UserService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('sends only the six editable fields to the current profile endpoint', () => {
    const editable = {
      firstName: 'Jane', lastName: 'Roe', phone: '+20 100 123 4567', specialization: 'Design',
      skills: 'Figma', experience: null
    };
    const profile = { ...editable, id: 17, role: 'USER', email: 'jane@example.com' };
    service.updateProfile(profile).subscribe();
    const request = http.expectOne({ method: 'PUT', url: me });
    expect(request.request.body).toEqual(editable);
    request.flush(profile);
  });

  it('retrieves the signed-in account’s CV as a PDF blob', () => {
    const pdf = new Blob(['%PDF-1.7'], { type: 'application/pdf' });
    service.downloadCv().subscribe(file => expect(file).toBe(pdf));
    const request = http.expectOne({ method: 'GET', url: me + '/cv' });
    expect(request.request.responseType).toBe('blob');
    request.flush(pdf);
  });
});
