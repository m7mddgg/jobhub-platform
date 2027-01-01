import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { NgForm, NgModel } from '@angular/forms';
import { TranslatePipe } from '../language/language';

// Stands under a field that must not stay empty.
@Component({
  imports: [TranslatePipe],
  changeDetection: ChangeDetectionStrategy.Eager,
  selector: 'app-required',
  template: `
    @if (field().touched && field().hasError('required')) {
      <small role="alert">{{ 'This field is required.' | tr }}</small>
    } @else if (field().touched && field().invalid && problem()) {
      <small role="alert">{{ problem() }}</small>
    }`,
  styles: 'small { display: block; margin-top: 7px; color: #b91c1c; font-size: 12px; }'
})
export class RequiredComponent {
  readonly field = input.required<NgModel>();
  // What to say when something was typed but it is not valid.
  readonly problem = input('');
}

// Marks every field that still needs something, and moves to the first one.
export function showMissing(form: NgForm, event: Event): void {
  form.control.markAllAsTouched();
  (event.target as HTMLElement).querySelector<HTMLElement>('input.ng-invalid, textarea.ng-invalid')?.focus();
}
