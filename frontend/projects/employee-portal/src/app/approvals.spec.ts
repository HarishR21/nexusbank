import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Approvals } from './approvals';

it('refreshes a competing claim using the task and revision the reviewer inspected', () => {
  TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  const http = TestBed.inject(HttpTestingController);
  const fixture = TestBed.createComponent(Approvals);
  fixture.componentRef.setInput('employee', 'NB-2');
  fixture.componentRef.setInput('operations', true);
  const inbox = '/api/v1/staff/approvals?status=PENDING&page=0';
  const item = { id: 'a', task: 't', revision: 2, kind: 'OVERRIDE', eligible: true, live: true };
  http.expectOne(inbox).flush([item]);
  const component = fixture.componentInstance;
  component.inspect(item.id);
  http.expectOne('/api/v1/staff/approvals/a').flush({ item, events: [], diagram: '' });
  component.act(component.detail()!.item, 'CLAIM');
  const claim = http.expectOne('/api/v1/staff/approvals/a');
  expect(claim.request.method).toBe('POST');
  expect(claim.request.body).toMatchObject({ task: 't', revision: 2, action: 'CLAIM' });
  claim.flush({}, { status: 409, statusText: 'Conflict' });
  http.expectOne(inbox).flush([{ ...item, owner: 'NB-3' }]);
  expect(component.detail()).toBeNull();
  expect(component.rows()[0].owner).toBe('NB-3');
  expect(component.message()).toContain('refreshed');
  http.verify();
});
