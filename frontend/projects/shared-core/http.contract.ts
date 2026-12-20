import { ApplicationConfig } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TransfersService, Instruction } from '@nb/api';
import { confirmTransfer, PortalError } from '@nb/core';
import { firstValueFrom } from 'rxjs';
import { describe, beforeEach, afterEach, it, expect } from 'vitest';

export function testPortalHttp(config: ApplicationConfig) {
  describe('portal HTTP contract', () => {
    const path = '/api/v1/transfers';
    const input: Instruction = {
      accountId: crypto.randomUUID(),
      beneficiaryId: crypto.randomUUID(),
      amount: '125.50',
      currency: 'INR',
    };
    let api: TransfersService;
    let http: HttpTestingController;
    beforeEach(() => {
      TestBed.configureTestingModule({
        providers: [...config.providers, provideHttpClientTesting()],
      });
      api = TestBed.inject(TransfersService);
      http = TestBed.inject(HttpTestingController);
    });
    afterEach(() => {
      document.cookie = 'XSRF-TOKEN=; Max-Age=0; Path=/';
      http.verify();
    });

    it('passes the opaque cursor unchanged and accepts an empty final page', async () => {
      const first = firstValueFrom(api.listTransfers());
      const read = http.expectOne(path);
      expect(read.request.method).toBe('GET');
      expect(read.request.headers.has('X-XSRF-TOKEN')).toBe(false);
      const cursor = 'a+b/c==&x';
      read.flush({ content: [{ id: crypto.randomUUID(), status: 'PENDING' }], nextCursor: cursor });
      const last = firstValueFrom(api.listTransfers((await first).nextCursor!));
      http
        .expectOne(path + '?cursor=' + encodeURIComponent(cursor))
        .flush({ content: [], nextCursor: null });
      expect(await last).toEqual({ content: [], nextCursor: null });
    });

    it('rejects missing CSRF and blank command keys before dispatch', async () => {
      await expect(
        firstValueFrom(api.submitTransfer(crypto.randomUUID(), input)),
      ).rejects.toMatchObject({ code: 'CSRF_REQUIRED' });
      document.cookie = 'XSRF-TOKEN=sample; Path=/';
      await expect(firstValueFrom(api.submitTransfer('', input))).rejects.toMatchObject({
        code: 'COMMAND_KEY_REQUIRED',
      });
    });

    it('does not attach portal headers to other origins', () => {
      document.cookie = 'XSRF-TOKEN=sample; Path=/';
      const url = 'https://other.invalid/api/v1/transfers';
      TestBed.inject(HttpClient).post(url, {}).subscribe();
      const req = http.expectOne(url);
      expect(req.request.headers.has('X-XSRF-TOKEN')).toBe(false);
      expect(req.request.headers.has('X-Correlation-ID')).toBe(false);
      req.flush({});
    });

    it.each([401, 403])('maps %i without exposing details', async (status) => {
      const response = firstValueFrom(api.listTransfers());
      const correlationId = crypto.randomUUID();
      http
        .expectOne(path)
        .flush(
          { code: 'API_DENIED', detail: 'private detail', correlationId },
          { status, statusText: 'Denied' },
        );
      await expect(response).rejects.toMatchObject({
        status,
        correlationId,
        code: 'API_DENIED',
        message: status === 401 ? 'Sign in to continue.' : 'This action is not permitted.',
      });
    });

    it('never replays uncertain commands on subscription and keeps the reviewed payload for explicit recovery', async () => {
      document.cookie = 'XSRF-TOKEN=sample; Path=/';
      const draft = { ...input };
      const confirmed = confirmTransfer(api, draft);
      draft.amount = '200.00';
      const result = firstValueFrom(confirmed.submission);
      const post = http.expectOne(path);
      expect(post.request.method).toBe('POST');
      expect(post.request.headers.get('X-XSRF-TOKEN')).toBe('sample');
      const key = post.request.headers.get('Idempotency-Key');
      const trace = post.request.headers.get('X-Correlation-ID');
      expect(trace).toBeTruthy();
      expect(key).not.toBe(trace);
      expect(post.request.body).toEqual(input);
      post.error(new ProgressEvent('error'));
      await expect(result).rejects.toBeInstanceOf(PortalError);
      await expect(firstValueFrom(confirmed.submission)).rejects.toMatchObject({ status: 0 });
      http.expectNone(path);
      const retry = firstValueFrom(confirmed.retryAfterReconciliation());
      const replay = http.expectOne(path);
      expect(replay.request.headers.get('Idempotency-Key')).toBe(key);
      expect(replay.request.headers.get('X-Correlation-ID')).not.toBe(trace);
      expect(replay.request.body).toEqual(input);
      replay.flush(
        { id: crypto.randomUUID(), status: 'PENDING' },
        { status: 202, statusText: 'Accepted' },
      );
      expect((await retry).status).toBe('PENDING');
    });
  });
}
