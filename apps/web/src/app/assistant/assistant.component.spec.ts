import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { DeferBlockState, TestBed } from '@angular/core/testing';
import { AssistantComponent } from './assistant.component';
import { AssistantService } from './assistant.service';

describe('AssistantComponent', () => {
  const url = 'http://localhost:8080/api/assistant';
  const job = {source: 'AiTrainer', id: 3, company: 'Mercor', title: 'Arabic Writer', tags: [], salary: '$20/hr', category: null,
    jobType: null, location: null, url: 'https://aitrainer.work/jobs/3', applyUrl: 'https://work.mercor.com/jobs/3'};
  let http: HttpTestingController;

  beforeEach(() => {
    window.matchMedia ??= (() => ({matches: true})) as never;
    TestBed.configureTestingModule({imports: [AssistantComponent], providers: [provideHttpClient(), provideHttpClientTesting()]});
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
