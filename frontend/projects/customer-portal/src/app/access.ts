import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { PortalError, Session, Workspace, type Tool } from '@nb/core';
import { PaymentVerification } from './payment-verification';

interface AccessView {
  nextScreen: 'APPLICATION_STATUS' | 'BANKING' | 'RESTRICTED';
  permittedActions: string[];
}

@Component({
  selector: 'app-root',
  imports: [Workspace, PaymentVerification],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './access.html',
})
export class Access {
  private readonly http = inject(HttpClient);
  private readonly session = inject(Session);
  protected readonly screen = signal<string>('loading');
  protected readonly authorized = signal(false);
  protected readonly canVerify = signal(false);

  protected readonly links = computed<Tool[]>(() => {
    const links: Tool[] = [];
    if (this.screen() === 'BANKING' && this.canVerify()) links.push('verify');
    if (this.authorized()) links.push('security');
    return links;
  });

  constructor() {
    this.http.get<AccessView>('/api/v1/me').subscribe({
      next: (view) => {
        if (!Array.isArray(view?.permittedActions)) {
          this.screen.set('denied');
          return;
        }
        this.authorized.set(view.permittedActions.includes('MANAGE_OWN_SESSIONS'));
        this.canVerify.set(view.permittedActions.includes('VERIFY_TRANSACTION'));
        const needed =
          view.nextScreen === 'BANKING' ? 'VIEW_BANKING_DASHBOARD' : 'VIEW_OWN_APPLICATION';
        this.screen.set(
          view.nextScreen === 'RESTRICTED' || view.permittedActions.includes(needed)
            ? view.nextScreen
            : 'denied',
        );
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
