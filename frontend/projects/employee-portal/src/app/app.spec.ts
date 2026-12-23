import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes, sections } from './app.routes';

it('loads each workspace and redirects unknown links to the landing page', async () => {
  TestBed.configureTestingModule({ providers: [provideRouter(routes)] });
  const harness = await RouterTestingHarness.create();
  for (const section of [...sections, { ...sections[0], path: 'unknown' }]) {
    await harness.navigateByUrl('/' + section.path);
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toBe(section.label);
  }
});

import { App } from './app';
import { Router } from '@angular/router';

it('marks the current page and moves focus into the workspace', async () => {
  TestBed.configureTestingModule({ providers: [provideRouter(routes)] });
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
