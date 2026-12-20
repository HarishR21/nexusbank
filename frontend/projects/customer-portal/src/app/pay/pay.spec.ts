import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { Session } from '@nb/core';
import { vi } from 'vitest';
import { routes } from '../app.routes';
import { Draft } from './draft';

const url = '/sample-recipients.json';
let http: HttpTestingController;
beforeEach(() => {
  TestBed.configureTestingModule({
    providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter(routes)],
  });
  http = TestBed.inject(HttpTestingController);
});
afterEach(() => {
  vi.useRealTimers();
  http.verify();
});

it('cancels superseded requests and drops pending work on logout', async () => {
  const harness = await RouterTestingHarness.create('/pay');
  const draft = harness.routeDebugElement!.injector.get(Draft);
  vi.useFakeTimers();
  draft.search('ce');
  vi.advanceTimersByTime(250);
  const stale = http.expectOne(url);
  draft.search('la');
  expect(stale.cancelled).toBe(true);
  expect(draft.loading()).toBe(true);
  vi.advanceTimersByTime(250);
  const pending = http.expectOne(url);
  draft.form.controls.amount.setValue('125.00');
  TestBed.inject(Session).end();
  expect(pending.cancelled).toBe(true);
  expect(draft.form.getRawValue()).toEqual({ recipient: '', amount: '' });
  expect(draft.matches()).toEqual([]);
  expect(draft.query()).toBe('');
  expect(draft.loading()).toBe(false);
});

it('renders search recovery, preserves reviewed values on edit and clears on finish', async () => {
  const harness = await RouterTestingHarness.create('/pay');
  const root = harness.routeNativeElement!;
  const field = root.querySelector<HTMLInputElement>('input[type=search]')!;
  const amount = root.querySelector<HTMLInputElement>('input[formControlName=amount]')!;
  const select = root.querySelector('select')!;
  const enter = (element: HTMLInputElement, value: string) => {
    element.value = value;
    element.dispatchEvent(new Event('input'));
    harness.detectChanges();
  };
  enter(amount, '125.50');
  enter(field, 'ced');
  expect(root.textContent).toContain('Searching');
  const lookup = () => vi.waitFor(() => http.expectOne(url), { timeout: 3000 });
  (await lookup()).flush(null, { status: 503, statusText: 'Unavailable' });
  harness.detectChanges();
  expect(root.textContent).toContain('Search unavailable');
  root.querySelector<HTMLButtonElement>('[role=status] button')!.click();
  (await lookup()).flush(['Cedar Books', 'Lake Cafe']);
  harness.detectChanges();
  expect(select.options.length).toBe(2);
  select.selectedIndex = 1;
  select.dispatchEvent(new Event('change'));
  expect(amount.value).toBe('125.50');
  root.querySelector('form')!.requestSubmit();
  const router = TestBed.inject(Router);
  await vi.waitFor(() => expect(router.url).toBe('/pay/review'));
  harness.detectChanges();
  expect(root.textContent).toContain('INR 125.50');
  await harness.navigateByUrl('/pay');
  expect(root.querySelector('select')!.value).toBe('Cedar Books');
  await harness.navigateByUrl('/pay/review');
  root.querySelector<HTMLButtonElement>('footer button')!.click();
  await vi.waitFor(() => expect(router.url).toBe('/pay'));
  harness.detectChanges();
  expect(root.querySelector<HTMLInputElement>('input[formControlName=amount]')!.value).toBe('');
});

it('rejects invalid amounts and isolates successive feature visits', async () => {
  const harness = await RouterTestingHarness.create('/pay');
  const draft = harness.routeDebugElement!.injector.get(Draft);
  for (const value of ['0.00', '-1.00', '1.999', '3e2']) {
    draft.form.controls.amount.setValue(value);
    expect(draft.form.controls.amount.invalid).toBe(true);
  }
  draft.form.controls.amount.setValue('45.00');
  await harness.navigateByUrl('/more');
  await harness.navigateByUrl('/pay/review');
  expect(harness.routeNativeElement!.textContent).toContain('No draft');
  const next = harness.routeDebugElement!.injector.get(Draft);
  expect(next).not.toBe(draft);
  expect(next.form.controls.amount.value).toBe('');
});
