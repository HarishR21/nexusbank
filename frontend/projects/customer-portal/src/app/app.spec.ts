import { provideHttpClient } from '@angular/common/http';
import { DeferBlockBehavior, DeferBlockState, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes, sections } from './app.routes';

it('loads each workspace and redirects unknown links to the landing page', async () => {
  TestBed.configureTestingModule({ providers: [provideHttpClient(), provideRouter(routes)] });
  const harness = await RouterTestingHarness.create();
  for (const section of [...sections, { ...sections[0], path: 'unknown' }]) {
    await harness.navigateByUrl('/' + section.path);
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toBe(section.label);
  }
});

import { App } from './app';
import { Router } from '@angular/router';

it('marks the current page and moves focus into the workspace', async () => {
  TestBed.configureTestingModule({ providers: [provideHttpClient(), provideRouter(routes)] });
  const fixture = TestBed.createComponent(App);
  fixture.detectChanges();
  const root: HTMLElement = fixture.nativeElement;
  await TestBed.inject(Router).navigateByUrl('/' + sections[1].path);
  await fixture.whenStable();
  expect(root.querySelector('[aria-current="page"]')?.textContent?.trim()).toBe(sections[1].label);
  expect(document.activeElement).toBe(root.querySelector('main'));
  const skip = root.querySelector<HTMLAnchorElement>('.skip')!;
  skip.focus();
  skip.click();
  expect(document.activeElement).toBe(root.querySelector('main'));
});

it('validates, filters and resets the sample directory and switches themes', async () => {
  TestBed.configureTestingModule({
    providers: [provideHttpClient(), provideRouter(routes)],
    deferBlockBehavior: DeferBlockBehavior.Manual,
  });
  const fixture = TestBed.createComponent(App);
  fixture.detectChanges();
  await TestBed.inject(Router).navigateByUrl('/' + sections[0].path);
  await fixture.whenStable();
  const root: HTMLElement = fixture.nativeElement;
  const select = root.querySelector('select')!;
  const choose = (mode: string) => {
    select.value = mode;
    select.dispatchEvent(new Event('change'));
    expect(localStorage.getItem('nb-theme')).toBe(mode);
  };
  choose('dark');
  expect(document.documentElement.classList.contains('nb-dark')).toBe(true);
  choose('light');
  expect(document.documentElement.classList.contains('nb-dark')).toBe(false);
  choose('system');
  localStorage.removeItem('nb-theme');
  const [directory] = await fixture.getDeferBlocks();
  await directory.render(DeferBlockState.Complete);
  const field = root.querySelector('input')!;
  const search = async (text: string) => {
    field.value = text;
    field.dispatchEvent(new Event('input'));
    root.querySelector('form')!.requestSubmit();
    await fixture.whenStable();
  };
  await search(' ');
  expect(field.getAttribute('aria-invalid')).toBe('true');
  await search('PARK');
  expect(root.querySelectorAll('tbody tr')).toHaveLength(2);
  await search('unknown');
  expect(root.textContent).toContain('No matches');
  root.querySelector<HTMLButtonElement>('form button[type=button]')!.click();
  await fixture.whenStable();
  expect(root.querySelectorAll('tbody tr')).toHaveLength(3);
}, 20000);
