import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { PortalError, Session, SessionControls } from '@nb/core';
import { PaymentVerification } from './payment-verification';

interface AccessView {
  nextScreen: 'APPLICATION_STATUS' | 'BANKING' | 'RESTRICTED';
  permittedActions: string[];
}

@Component({
  selector: 'app-root',
  imports: [SessionControls, PaymentVerification],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main>
      <strong>NexusBank</strong>
      @switch (screen()) {
        @case ('loading') {
          <p role="status">Checking your session…</p>
        }
        @case ('public') {
          <h1>Customer sign-in</h1>
          <p>Use your verified email address, password and the code sent to your inbox.</p>
          <a href="/auth/login">Sign in</a>
        }
        @case ('APPLICATION_STATUS') {
          <h1>Application status</h1>
          <p>You have applicant access. Account services require an approved application.</p>
        }
        @case ('BANKING') {
          <h1>Banking dashboard</h1>
          <p>Digital banking is active. Account details are not available in this preview.</p>
          @if (canVerify()) {
            <nb-payment-verification />
          }
        }
        @case ('RESTRICTED') {
          <h1>Restricted access</h1>
        }
        @case ('denied') {
          <h1>Access denied</h1>
        }
        @default {
          <p role="alert">Session unavailable. Please try again.</p>
          <a href="/access">Retry</a>
        }
      }
      @if (authorized()) {
        <nb-session-controls />
      }
      @if (screen() !== 'public' && screen() !== 'loading') {
        <button (click)="logout()">Sign out</button>
      }
    </main>
  `,
  styles: `
    main {
      max-width: 34rem;
      margin: 10vh auto;
      padding: 2rem;
      background: white;
      border-radius: 1rem;
    }
    strong {
      color: var(--accent);
    }
    a,
    button {
      display: inline-block;
      padding: 0.75rem 1rem;
      border: 0;
      border-radius: 0.5rem;
      background: var(--accent);
      color: white;
      font: inherit;
      cursor: pointer;
    }
  `,
})
export class Access {
  private readonly http = inject(HttpClient);
  private readonly session = inject(Session);
  protected readonly screen = signal<string>('loading');
  protected readonly authorized = signal(false);
  protected readonly canVerify = signal(false);

  constructor() {
    this.http.get<AccessView>('/api/v1/me').subscribe({
      next: (view) => {
        if (!Array.isArray(view?.permittedActions)) {
          this.screen.set('denied');
          return;
        }
        this.authorized.set(view.permittedActions.includes('MANAGE_OWN_SESSIONS'));
        this.canVerify.set(view.permittedActions.includes('VERIFY_TRANSACTION'));
        const needed = view.nextScreen === 'BANKING' ? 'VIEW_BANKING_DASHBOARD' : 'VIEW_OWN_APPLICATION';
        this.screen.set(view.nextScreen === 'RESTRICTED' || view.permittedActions.includes(needed)
          ? view.nextScreen : 'denied');
      },
      error: (error: PortalError) => {
        this.screen.set(
          error.status === 401 ? 'public' : error.status === 403 ? 'denied' : 'error',
        );
      },
    });
  }

  protected logout() {
    this.screen.set('loading');
    this.http.post('/auth/logout', null).subscribe({
      next: () => {
        this.session.signedOut();
        location.replace('/access');
      },
      error: () => this.screen.set('error'),
    });
  }
}
