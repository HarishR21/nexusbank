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

it('uses the returned task and revision to resubmit corrected evidence', () => {
  TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  const http = TestBed.inject(HttpTestingController);
  const fixture = TestBed.createComponent(Approvals);
  fixture.componentRef.setInput('employee', 'NB-1');
  fixture.componentRef.setInput('operations', false);
  const component = fixture.componentInstance;
  const base = '/api/v1/staff/approvals';
  http.expectOne(base + '?status=PENDING&page=0').flush([]);
  component.inspect('a');
  http.expectOne(base + '/a').flush({
    item: { id: 'a', task: null, returned_task: 'old', revision: 3, status: 'RETURNED', editable: true },
    events: [], diagram: '',
  });
  component.act(component.detail()!.item, 'REVISE', ' Weekend cover ', '0123');
  const update = http.expectOne(base + '/a/revisions');
  expect(update.request.method).toBe('POST');
  expect(update.request.body).toEqual({
    task: 'old', revision: 3, amendment: 'Weekend cover', destination: '0123',
  });
  update.flush(null);
  http.expectOne(base + '?status=SUBMITTED&page=0').flush([]);
  expect(component.detail()).toBeNull();
  http.verify();
});

it('retries an observed failed attempt only once and refreshes the queue after conflict', () => {
  TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  const http = TestBed.inject(HttpTestingController);
  const fixture = TestBed.createComponent(Approvals);
  fixture.componentRef.setInput('employee', 'NB-2');
  fixture.componentRef.setInput('operations', true);
  const component = fixture.componentInstance;
  const base = '/api/v1/staff/approvals';
  http.expectOne(base + '?status=PENDING&page=0').flush([]);
  component.load('Failed', 0);
  const failed = base + '?status=FAILED&page=0';
  http.expectOne(failed).flush([{ id: 'a', revision: 2, attempt: 3, retryable: true }]);
  const row = component.rows()[0];
  component.retry(row, '   ');
  component.retry(row, ' Drawer closed ');
  component.retry(row, 'Double click');
  const call = http.expectOne(base + '/a/retry');
  expect(call.request.body).toEqual({ revision: 2, attempt: 3, reason: 'Drawer closed' });
  call.flush({}, { status: 409, statusText: 'Conflict' });
  http.expectOne(failed).flush([]);
  expect(component.rows()).toEqual([]);
  expect(component.message()).toContain('History');
  http.verify();
});
