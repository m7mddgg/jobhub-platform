import { Component, DestroyRef, ElementRef, inject, NgZone, signal, viewChild } from '@angular/core';
import { TranslatePipe } from '../language/language';
import { AssistantService } from './assistant.service';
import { ChatComponent } from './chat.component';

const GREETED = 'jobhub-greeted';

// The button that opens the chat, and a greeting once per visit. The chat itself loads on the first click.
@Component({
  selector: 'app-assistant',
  imports: [ChatComponent, TranslatePipe],
  template: `
    @if (greeting() && !chat.open()) {
      <div class="greeting" role="status">
        <button type="button" class="hello" (click)="chat.open.set(true)">
          <strong>{{ 'Welcome!' | tr }} 👋</strong>
          <span>{{ 'Can I help you find work that suits you today?' | tr }}</span>
        </button>
        <button type="button" class="dismiss" [attr.aria-label]="'Close' | tr" (click)="greeting.set(false)">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 6l12 12M18 6 6 18"/></svg>
        </button>
      </div>
    }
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
    .greeting {
      position: fixed;
      z-index: 900;
      bottom: calc(82px + env(safe-area-inset-bottom));
      inset-inline-end: 20px;
      display: flex;
      align-items: flex-start;
      width: min(300px, calc(100vw - 28px));
      background: var(--surface);
      border: 1px solid #cbd5e1;
      border-radius: 16px;
      border-end-end-radius: 4px;
      box-shadow: 0 12px 34px rgba(15, 23, 42, .22);
    }
    .hello { flex: 1; min-width: 0; padding: 13px 0 14px; padding-inline-start: 16px; background: none; text-align: start; line-height: 1.55; }
    .hello strong { display: block; color: #0f172a; font-size: 15px; }
    .hello span { color: var(--text-secondary); font-size: 14px; }
    .dismiss { flex: none; display: grid; place-items: center; width: 44px; height: 44px; background: none; color: #475569; }
    .dismiss svg { width: 18px; height: 18px; }
    .greeting button:focus-visible { outline: 3px solid #2563eb; outline-offset: -3px; border-radius: 14px; }
    @media (prefers-reduced-motion: no-preference) {
      .greeting { animation: rise .35s ease-out; }
    }
    @keyframes rise { from { opacity: 0; transform: translateY(12px); } }
    svg { width: 22px; height: 22px; fill: none; stroke: currentColor; stroke-width: 1.9; stroke-linecap: round; stroke-linejoin: round; }
    @media (max-width: 550px) {
      .launcher { inset-inline-end: 14px; bottom: calc(14px + env(safe-area-inset-bottom)); }
      .greeting { inset-inline-end: 14px; bottom: calc(74px + env(safe-area-inset-bottom)); }
    }
  `
})
export class AssistantComponent {
  readonly chat = inject(AssistantService);
  readonly greeting = signal(false);
  private readonly launcher = viewChild.required<ElementRef<HTMLButtonElement>>('launcher');

  constructor() {
    // Outside the zone, so the page does not count as busy while they wait.
    const timers = inject(NgZone).runOutsideAngular(() => [
      setTimeout(() => this.greet(), 2000), setTimeout(() => this.greeting.set(false), 22_000)
    ]);
    inject(DestroyRef).onDestroy(() => timers.forEach(clearTimeout));
  }

  private greet(): void {
    if (this.chat.open()) return;
    try {
      if (sessionStorage.getItem(GREETED)) return;
      sessionStorage.setItem(GREETED, '1');
    } catch {
      // Without storage the greeting can come back after a reload.
    }
    this.greeting.set(true);
  }

  close(): void {
    this.greeting.set(false);
    this.chat.open.set(false);
    // The button is hidden until the page is drawn again.
    setTimeout(() => this.launcher().nativeElement.focus());
  }
}
