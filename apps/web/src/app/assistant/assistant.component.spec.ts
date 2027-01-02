import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { DeferBlockState, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { vi } from 'vitest';
import { AuthService } from '../service/auth.service';
import { AssistantComponent } from './assistant.component';
import { AssistantService } from './assistant.service';

describe('AssistantComponent', () => {
  const url = 'http://localhost:8080/api/assistant';
  const job = {source: 'AiTrainer', id: 3, company: 'Mercor', title: 'Arabic Writer', tags: [], salary: '$20/hr', category: null,
    jobType: null, location: null, url: 'https://aitrainer.work/jobs/3', applyUrl: 'https://work.mercor.com/jobs/3'};
  const member = signal(true);
  let http: HttpTestingController;

  beforeEach(() => {
    member.set(true);
    sessionStorage.clear();
    window.matchMedia ??= (() => ({matches: true})) as never;
    TestBed.configureTestingModule({imports: [AssistantComponent], providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
      {provide: AuthService, useValue: {isLoggedIn: member, checking: () => false}}]});
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function openChat() {
    const fixture = TestBed.createComponent(AssistantComponent);
    fixture.detectChanges();
    const page: HTMLElement = fixture.nativeElement;
    expect(page.querySelector('app-chat')).toBeNull();
    page.querySelector<HTMLButtonElement>('.launcher')!.click();
    await (await fixture.getDeferBlocks())[0].render(DeferBlockState.Complete);
    await fixture.whenStable();
    return {fixture, page};
  }

  it('sends the conversation and shows projects as cards', async () => {
    const {fixture, page} = await openChat();
    page.querySelector<HTMLButtonElement>('.ideas button')!.click();
    fixture.detectChanges();
    expect(page.querySelector('.typing')).toBeTruthy();
    const first = http.expectOne(url);
    expect(first.request.body).toEqual({messages: [{visitor: true, text: 'I am a beginner. Where do I start?', jobs: []}]});
    first.flush({parts: [{text: 'Try this', job: null}, {text: 'It needs no experience', job, experienced: true}]});
    fixture.detectChanges();
    expect(page.querySelector('.typing')).toBeNull();
    const card = page.querySelector('.job')!;
    expect(card.textContent).toContain('It needs no experience');
    expect(card.textContent).toContain('$20/hr');
    expect(card.querySelector('.level')!.textContent).toContain('experienced');
    expect(card.querySelector('a')!.href).toBe('https://work.mercor.com/jobs/3');
    expect(card.querySelector('a')!.textContent).toContain('Apply on Mercor');

    const box = page.querySelector('textarea')!;
    box.value = '  What about this one? ';
    box.dispatchEvent(new Event('input'));
    box.dispatchEvent(new KeyboardEvent('keydown', {key: 'Enter'}));
    const second = http.expectOne(url);
    expect(second.request.body.messages.slice(1)).toEqual([
      {visitor: false, text: 'Try this\nIt needs no experience', jobs: ['AiTrainer/3']},
      {visitor: true, text: 'What about this one?', jobs: []}]);
    second.flush({parts: [{text: '<b>No</b>'}]});
    fixture.detectChanges();
    expect(page.querySelector('.log b')).toBeNull();
  });

  it('gives a guest one answer and goes on after the sign-in', async () => {
    member.set(false);
    const {fixture, page} = await openChat();
    const chat = TestBed.inject(AssistantService);
    chat.send('Hello');
    http.expectOne(url).flush({parts: [{text: 'Hi'}]});
    fixture.detectChanges();
    expect(page.querySelector('textarea')).toBeNull();
    expect([...page.querySelectorAll('.gate a')].map(link => link.getAttribute('href'))).toEqual(['/register', '/login']);
    chat.send('More');
    http.expectNone(url);
    chat.signIn();
    expect(sessionStorage.getItem('jobhub-chat')).toContain('Hello');
    member.set(true);
    fixture.detectChanges();
    expect(sessionStorage.getItem('jobhub-chat')).toBeNull();
    expect(page.querySelector('textarea')).toBeTruthy();
    expect(page.querySelectorAll('.message')).toHaveLength(3);
  });

  it('answers the refused message after a sign-in that left the page', () => {
    member.set(false);
    sessionStorage.setItem('jobhub-chat', JSON.stringify([{visitor: true, parts: [{text: 'Hello again'}]}]));
    const chat = TestBed.inject(AssistantService);
    TestBed.tick();
    expect(chat.locked()).toBe(true);
    member.set(true);
    TestBed.tick();
    expect(chat.open()).toBe(true);
    http.expectOne(url).flush({parts: [{text: 'Hi'}]});
    expect(chat.messages()).toHaveLength(2);
  });

  it('greets once per visit', () => {
    vi.useFakeTimers();
    try {
      const greeting = () => {
        const fixture = TestBed.createComponent(AssistantComponent);
        vi.advanceTimersByTime(2000);
        fixture.detectChanges();
        return fixture.nativeElement.querySelector('.greeting');
      };
      expect(greeting()?.textContent).toContain('Welcome!');
      expect(greeting()).toBeNull();
    } finally {
      vi.useRealTimers();
    }
  });

  it('offers another try without repeating the message', async () => {
    const {fixture, page} = await openChat();
    const chat = TestBed.inject(AssistantService);
    chat.send('Hello');
    chat.send('A second message while waiting');
    http.expectOne(url).flush(null, {status: 429, statusText: 'Too many'});
    fixture.detectChanges();
    expect(page.querySelector('[role=alert]')!.textContent).toContain('many messages');
    page.querySelector<HTMLButtonElement>('[role=alert] button')!.click();
    const again = http.expectOne(url);
    expect(again.request.body.messages).toHaveLength(1);
    again.flush(null, {status: 503, statusText: 'Off'});
    fixture.detectChanges();
    expect(page.querySelector('[role=alert]')!.textContent).toContain('not available');

    page.querySelector<HTMLButtonElement>('.new')!.click();
    fixture.detectChanges();
    expect(page.querySelectorAll('.message')).toHaveLength(1);
    page.querySelector<HTMLButtonElement>('.close')!.click();
    fixture.detectChanges();
    expect(page.querySelector('app-chat')).toBeNull();
  });
});
