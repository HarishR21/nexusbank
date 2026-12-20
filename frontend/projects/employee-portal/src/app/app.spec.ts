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
