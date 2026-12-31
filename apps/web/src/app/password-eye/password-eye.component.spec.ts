import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { PasswordEyeComponent } from './password-eye.component';

@Component({
  imports: [PasswordEyeComponent],
  template: '<form><input #field type="password" value="secret"><app-password-eye [field]="field"/></form>'
})
class FormComponent {}

describe('PasswordEyeComponent', () => {
  it('shows the password, and hides it again before the form is sent', () => {
    TestBed.configureTestingModule({providers: [provideRouter([])]});
    const fixture = TestBed.createComponent(FormComponent);
    fixture.detectChanges();
    const input: HTMLInputElement = fixture.nativeElement.querySelector('input');
    const button: HTMLButtonElement = fixture.nativeElement.querySelector('button');
    expect([input.type, button.type, button.getAttribute('aria-label')]).toEqual(['password', 'button', 'Show password']);
    button.click();
    fixture.detectChanges();
    expect([input.type, input.value, button.getAttribute('aria-label')]).toEqual(['text', 'secret', 'Hide password']);
    fixture.nativeElement.querySelector('form').dispatchEvent(new Event('submit', {bubbles: true}));
    expect(input.type).toBe('password');
  });
});
