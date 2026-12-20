import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { providePortalHttp } from '@nb/core';
import { Access } from './access';

it.each([
  [401, undefined, 'Customer sign-in'],
  [403, undefined, 'Access denied'],
  [200, 'APPLICATION_STATUS', 'Application status'],
  [200, 'RESTRICTED', 'Restricted access'],
  [200, 'BANKING', 'Banking dashboard'],
] as const)('routes %s %s from the BFF', async (status, nextScreen, heading) => {
  TestBed.configureTestingModule({ providers: [providePortalHttp(), provideHttpClientTesting()] });
  const fixture = TestBed.createComponent(Access);
  const http = TestBed.inject(HttpTestingController);
  http.expectOne('/api/v1/me').flush({ nextScreen }, { status, statusText: 'Synthetic' });
  await fixture.whenStable();
  const page: HTMLElement = fixture.nativeElement;
  expect(page.querySelector('h1')?.textContent).toBe(heading);
  expect(!!page.querySelector('a[href="/auth/login"]')).toBe(status === 401);
  expect(page.querySelector('nav')).toBeNull();
  http.verify();
});
