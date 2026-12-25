import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CanActivateFn, provideRouter, RouterLink, RouterOutlet, withHashLocation } from '@angular/router';
import { catchError, exhaustMap, map, of, timer } from 'rxjs';
import { Session } from './session';
import { PortalError } from './http';

interface Device {
  reference: string;
  current: boolean;
  lastActivity: string;
  expiresAt: string;
}
interface Login {
  timestamp: string;
  outcome: string;
  endReason: string | null;
  reference: string;
}
const path = '/api/v1/me/sessions';

export const mayManageSessions: CanActivateFn = () =>
  inject(HttpClient).get<{ permittedActions: string[] }>('/api/v1/me').pipe(
    map((view) => view.permittedActions.includes('MANAGE_OWN_SESSIONS')),
    catchError(() => of(false)),
  );

@Component({
  imports: [DatePipe, RouterLink],
  template: `
    <section>
      <h2>Active sessions</h2>
      @for (device of devices(); track device.reference) {
        <article>
          <strong>{{ device.current ? 'This browser' : 'Other session' }}</strong>
          <p>Last active {{ device.lastActivity | date: 'medium' }}</p>
          @if (!device.current) {
            <button (click)="revoke(device.reference)">Revoke session</button>
          }
        </article>
      }
      <h2>Recent denied sign-ins · last 30 days</h2>
      @for (timestamp of denials(); track $index) {
        <p>{{ timestamp | date: 'medium' }} · Denied</p>
      } @empty {
        <p>No denied sign-ins to display.</p>
      }
      <h2>Successful sign-ins · last 30 days</h2>
      @for (item of history(); track item.reference) {
        <p>{{ item.timestamp | date: 'medium' }} · {{ item.endReason || item.outcome }}</p>
      }
      @if (cursor()) {
        <button (click)="loadHistory()">Older sign-ins</button>
      }
      <p role="status">{{ message() }}</p>
      <a routerLink="/">Close security settings</a>
    </section>
  `,
  styles: `
    section { padding: 1rem 0; }
    article { border-left: 3px solid #147561; padding: 0.5rem 1rem; margin-bottom: 1rem; }
    button { padding: 0.6rem; cursor: pointer; }
  `,
})
class SecuritySettings {
  private readonly http = inject(HttpClient);
  protected readonly devices = signal<Device[]>([]);
  protected readonly history = signal<Login[]>([]);
  protected readonly denials = signal<string[]>([]);
  protected readonly cursor = signal<string | null>(null);
  protected readonly message = signal('');

  constructor() {
    this.http.get<Device[]>(path).subscribe({
      next: (devices) => this.devices.set(devices),
      error: () => this.message.set('Could not load sessions.'),
    });
    this.loadHistory();
  }

  protected loadHistory() {
    const cursor = this.cursor();
    this.http.get<{ items: Login[]; nextCursor: string | null; denials: string[] }>('/api/v1/me/login-history', {
      params: cursor ? { cursor } : {},
    }).subscribe({
      next: (page) => {
        this.history.update((items) => [...items, ...page.items]);
          if (!cursor) this.denials.set(page.denials);
        this.cursor.set(page.nextCursor);
      },
      error: () => this.message.set('Could not load sign-ins.'),
    });
  }

  protected revoke(reference: string) {
    this.http.delete(path + '/' + reference).subscribe({
      next: () => {
        this.devices.update((devices) => devices.filter((item) => item.reference !== reference));
        this.message.set('Session revoked.');
      },
      error: () => this.message.set('Revocation could not be confirmed. Reload to check.'),
    });
  }
}

export function provideAccessRoutes() {
  return provideRouter([
    { path: 'security', canActivate: [mayManageSessions], component: SecuritySettings },
    { path: '', children: [] },
    { path: '**', redirectTo: '' },
  ], withHashLocation());
}

@Component({
  selector: 'nb-session-controls',
  imports: [RouterLink, RouterOutlet],
  template: `
    <p><a routerLink="/security">Security settings</a></p>
    @if (warning()) {
      <div role="alert">
        {{ warning() }}
        <button (click)="extend()">Continue session</button>
      </div>
    }
    <router-outlet />
  `,
})
export class SessionControls {
  private readonly http = inject(HttpClient);
  private readonly session = inject(Session);
  private readonly destroy = inject(DestroyRef);
  private reference?: string;
  private deadline = 0;
  protected readonly warning = signal('');

  constructor() {
    this.session.ended$.pipe(takeUntilDestroyed()).subscribe(() => location.replace('/access'));
    timer(0, 30000).pipe(
      exhaustMap(() => this.http.get<Device>(path + '/status').pipe(
        catchError((error: PortalError) => {
          if (error.status === 401 || error.status === 403) this.session.end();
          else this.warning.set('Session status unavailable.');
          return of(null);
        }),
      )),
      takeUntilDestroyed(),
    ).subscribe((device) => {
      if (device) this.update(device);
    });
    timer(0, 1000).pipe(takeUntilDestroyed()).subscribe(() => {
      if (!this.deadline) return;
      const left = Math.ceil((this.deadline - Date.now()) / 1000);
      if (left <= 0) this.session.end();
      else if (left <= 60) this.warning.set('Session ends in ' + left + ' seconds.');
    });
  }

  private update(device: Device) {
    if (this.reference && this.reference !== device.reference) {
      this.session.end();
      return;
    }
    this.reference = device.reference;
    this.deadline = Date.parse(device.expiresAt);
    this.warning.set('');
  }

  protected extend() {
    this.http.get<Device[]>(path).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: (devices) => {
        const current = devices.find((device) => device.current);
        if (current) this.update(current);
        else this.session.end();
      },
      error: () => this.session.end(),
    });
  }
}
