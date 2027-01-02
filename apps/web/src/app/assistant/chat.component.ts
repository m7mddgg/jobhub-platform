import { afterNextRender, Component, effect, ElementRef, inject, Injector, output, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { JobWords } from '../jobs/job-words';
import { SiteLogoComponent } from '../jobs/site-logo.component';
import { Language, TranslatePipe } from '../language/language';
import { SOURCES } from '../service/job.model';
import { AssistantService } from './assistant.service';

@Component({
  selector: 'app-chat',
  imports: [FormsModule, RouterLink, SiteLogoComponent, TranslatePipe],
  templateUrl: './chat.component.html',
  styleUrls: ['./chat.component.css']
})
export class ChatComponent {
  readonly chat = inject(AssistantService);
  readonly closed = output<void>();
  readonly names = SOURCES;
  readonly words = inject(JobWords);
  readonly draft = signal('');
  readonly ideas = ['I am a beginner. Where do I start?', 'I can program and want freelance work',
    'I write and translate', 'I want AI training work from Egypt'];
  private readonly language = inject(Language);
  private readonly injector = inject(Injector);
  private readonly log = viewChild.required<ElementRef<HTMLElement>>('log');
  private readonly input = viewChild<ElementRef<HTMLTextAreaElement>>('input');
  private readonly title = viewChild.required<ElementRef<HTMLElement>>('title');

  constructor() {
    // On a phone the keyboard would cover the suggestions, so only the title gets the focus there.
    afterNextRender(() => (matchMedia('(pointer: fine)').matches && this.input() || this.title()).nativeElement.focus());
    // The box that had the focus is gone, and Escape still has to close the chat.
    effect(() => {
      if (this.chat.locked()) afterNextRender(() => this.title().nativeElement.focus(), {injector: this.injector});
    });
    effect(() => {
      this.chat.messages();
      this.chat.waiting();
      this.chat.error();
      afterNextRender(() => this.showNewest(), {injector: this.injector});
    });
  }

  send(): void {
    if (this.chat.waiting()) return;
    this.chat.send(this.draft());
    this.draft.set('');
  }

  // Sends the suggestion in the language that the visitor sees.
  use(idea: string): void {
    this.chat.send(this.language.text(idea));
  }

  // An Arabic sentence can start with an English name, so the first letter does not decide.
  direction(text: string): 'rtl' | 'ltr' {
    return /[\u0600-\u06ff]/.test(text) ? 'rtl' : 'ltr';
  }

  enter(event: Event): void {
    // While someone picks a word on some keyboards, Enter belongs to the keyboard.
    if ((event as KeyboardEvent).isComposing) return;
    event.preventDefault();
    this.send();
  }

  // A long answer starts at its first line, and everything else at the end.
  private showNewest(): void {
    const log = this.log().nativeElement;
    const newest = log.querySelector<HTMLElement>('.message:last-of-type');
    const answered = !this.chat.waiting() && !this.chat.error() && this.chat.messages().at(-1)?.visitor === false;
    log.scrollTop = answered && newest ? newest.offsetTop - 60 : log.scrollHeight;
  }
}
