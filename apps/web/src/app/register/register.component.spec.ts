import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { vi } from 'vitest';
import { AppModule } from '../app.module';
import { RegisterComponent } from './register.component';

describe('RegisterComponent', () => {
  const register = 'http://localhost:8080/api/auth/register';
  let http: HttpTestingController;
  let fixture: ComponentFixture<RegisterComponent>;
  let component: RegisterComponent;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [AppModule],
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(RegisterComponent);
    component = fixture.componentInstance;
    Object.assign(component.user, {
      firstName: 'Sam', lastName: 'Ali', phone: ' ٠١٠ ١٢٣٤ ٥٦٧٨ ', email: 'sam@example.com', password: 'example-123'
    });
    fixture.detectChanges();
  });

  afterEach(() => {
    http.verify();
    vi.restoreAllMocks();
  });

  it('submits once and returns to login without forwarding credentials', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    component.register();
    component.register();
    http.expectOne('http://localhost:8080/api/auth/session').flush(null);
    http.expectOne('http://localhost:8080/api/auth/csrf').flush({token: 'csrf'});
    const req = http.expectOne({ method: 'POST', url: register });
    expect(req.request.body).toEqual({firstName: 'Sam', lastName: 'Ali', phone: '010 1234 5678', email: 'sam@example.com', password: 'example-123'});
    req.flush(null, { status: 201, statusText: 'Created' });
    expect(component.user.password).toBe('');
    expect(navigate).toHaveBeenCalledWith(['/login'], { state: { registered: true } });
  });

  it('says which fields are required and sends nothing until they are filled', async () => {
    Object.assign(component.user, {firstName: '', lastName: '', phone: '', email: '', password: ''});
    fixture.detectChanges();
    await fixture.whenStable();
    const dom = fixture.nativeElement as HTMLElement;
    const messages = () => [...dom.querySelectorAll('app-required small')].map(item => item.textContent);
    expect(messages()).toEqual([]);
    dom.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    fixture.detectChanges();
    expect(messages()).toEqual(Array(5).fill('This field is required.'));

    const phone = dom.querySelector<HTMLInputElement>('#phone')!;
    for (const [value, message] of [['123', 'Enter a valid phone number.'], ['call me now', 'Enter a valid phone number.'],
      ['01012345678', ''], ['+20 (10) 1234-5678', ''], ['٠١٠١٢٣٤٥٦٧٨', '']]) {
      phone.value = value;
      phone.dispatchEvent(new Event('input'));
      fixture.detectChanges();
      expect(phone.parentElement!.querySelector('app-required small')?.textContent ?? '').toBe(message);
    }
    http.expectNone('http://localhost:8080/api/auth/session');
  });

  it('waits for the emailed link and can send it again', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const text = () => { fixture.detectChanges(); return (fixture.nativeElement as HTMLElement).textContent; };
    component.register();
    http.expectOne('http://localhost:8080/api/auth/session').flush(null);
    http.expectOne('http://localhost:8080/api/auth/csrf').flush({token: 'csrf'});
    http.expectOne(register).flush(null, { status: 202, statusText: 'Accepted' });
    expect(text()).toContain('Check your email');
    expect(navigate).not.toHaveBeenCalled();
    component.register();
    http.expectOne('http://localhost:8080/api/auth/csrf').flush({token: 'csrf'});
    http.expectOne(register).flush(null, { status: 429, statusText: 'Too Many Requests' });
    expect(text()).toContain('Use the newest one');
  });

  it('lets the user correct an already registered address', () => {
    component.register();
    http.expectOne('http://localhost:8080/api/auth/session').flush(null);
    http.expectOne('http://localhost:8080/api/auth/csrf').flush({token: 'csrf'});
    http.expectOne(register).flush(null, { status: 409, statusText: 'Conflict' });
    expect(component.submitting).toBe(false);
    expect(component.errorMessage).toContain('already registered');
  });

  it('explains that a temporary address does not work', () => {
    component.register();
    http.expectOne('http://localhost:8080/api/auth/session').flush(null);
    http.expectOne('http://localhost:8080/api/auth/csrf').flush({token: 'csrf'});
    http.expectOne(register).flush(null, { status: 422, statusText: 'Unprocessable Content' });
    expect(component.errorMessage).toContain('Temporary email addresses');
  });

  it('checks the password length in UTF-8 bytes', () => {
    component.user.password = 'ع'.repeat(37);
    component.register();
    expect(component.passwordTooLong).toBe(true);
    http.expectNone(register);
  });
});

