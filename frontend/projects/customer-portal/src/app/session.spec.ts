import { TestBed } from '@angular/core/testing';
import { Session } from '@nb/core';
import { afterEach, expect, it, vi } from 'vitest';

afterEach(() => {
  TestBed.resetTestingModule();
  vi.unstubAllGlobals();
});

it('notifies another tab on sign-out without forwarding secrets or rebroadcasting', () => {
  const channels: Tab[] = [];
  class Tab {
    onmessage?: (event: { data: string }) => void;
    constructor() {
      channels.push(this);
    }
    postMessage = vi.fn((data: string) => {
      for (const tab of channels) {
        if (tab !== this) tab.onmessage?.({ data });
      }
    });
    close = vi.fn();
  }
  vi.stubGlobal('BroadcastChannel', Tab);
  const first = TestBed.inject(Session);
  const second = TestBed.runInInjectionContext(() => new Session());
  const cleared = vi.fn();
  second.ended$.subscribe(cleared);
  first.end();
  expect(cleared).not.toHaveBeenCalled();
  first.signedOut();
  expect(cleared).toHaveBeenCalledTimes(1);
  expect(channels[0].postMessage).toHaveBeenCalledWith('logout');
  expect(channels[1].postMessage).not.toHaveBeenCalled();
  TestBed.resetTestingModule();
  expect(channels[0].close).toHaveBeenCalledOnce();
});

it('clears local state even when tab messaging is unavailable', () => {
  vi.stubGlobal('BroadcastChannel', undefined);
  const session = TestBed.inject(Session);
  const cleared = vi.fn();
  session.ended$.subscribe(cleared);
  session.signedOut();
  expect(cleared).toHaveBeenCalledOnce();
});
