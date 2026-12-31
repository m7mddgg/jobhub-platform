import { Component, ElementRef, inject, viewChild } from '@angular/core';
import { TranslatePipe } from '../language/language';
import { AssistantService } from './assistant.service';
import { ChatComponent } from './chat.component';

// The button that opens the chat. The chat itself loads on the first click.
@Component({
  selector: 'app-assistant',
  imports: [ChatComponent, TranslatePipe],
  template: `
    <button #launcher type="button" class="launcher" [class.hidden]="chat.open()" (click)="chat.open.set(true)">
      <svg viewBox="0 0 24 24" aria-hidden="true">
        <path d="M4 5h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1h-8l-5 4v-4H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1Z"/>
        <path d="M8 11h.01M12 11h.01M16 11h.01"/>
      </svg>
      <span>{{ 'Ask the assistant' | tr }}</span>
    </button>
    @defer (when chat.open()) {
      @if (chat.open()) {
        <app-chat (closed)="close()"/>
      }
    }
  `,
  styles: `
    .launcher {
      position: fixed;
      z-index: 900;
      bottom: calc(20px + env(safe-area-inset-bottom));
      inset-inline-end: 20px;
      display: inline-flex;
      align-items: center;
      gap: 9px;
      min-height: 50px;
      padding: 0 20px 0 17px;
      border-radius: 25px;
      background: var(--secondary);
      color: white;
      font-size: 15px;
      font-weight: 700;
      box-shadow: 0 8px 24px rgba(15, 23, 42, .28);
    }
    .launcher:hover { background: #1e293b; }
    .launcher:focus-visible { outline: 3px solid #2563eb; outline-offset: 3px; }
    .launcher.hidden { display: none; }
    svg { width: 22px; height: 22px; fill: none; stroke: currentColor; stroke-width: 1.9; stroke-linecap: round; stroke-linejoin: round; }
    @media (max-width: 550px) {
      .launcher { inset-inline-end: 14px; bottom: calc(14px + env(safe-area-inset-bottom)); }
    }
  `
})
export class AssistantComponent {
  readonly chat = inject(AssistantService);
  private readonly launcher = viewChild.required<ElementRef<HTMLButtonElement>>('launcher');

  close(): void {
    this.chat.open.set(false);
    // The button is hidden until the page is drawn again.
    setTimeout(() => this.launcher().nativeElement.focus());
  }
}
