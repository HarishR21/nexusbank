import { Approvals } from './approvals';
import { Staffing } from './staffing';
import { Branches } from './branches';
import { HttpClient } from '@angular/common/http';
import { Session, Workspace, type Tool } from '@nb/core';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';

interface Staff {
  permittedActions: string[];
  employeeNumber: string;
  role: string;
  branchId: string | null;
}

@Component({
  selector: 'app-root',
  imports: [Approvals, Workspace, Branches, Staffing],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './access.html',
})
export class Access {
  private readonly http = inject(HttpClient);
  private readonly session = inject(Session);
  protected readonly failed = signal(false);
  protected readonly staff = signal<Staff | null>(null);
  protected readonly message = signal('Checking staff access…');

  protected readonly links = computed<Tool[]>(() => {
    const user = this.staff();
    if (!user) return [];
    const actions = user.permittedActions;
    const links: Tool[] = [];
    if (
      actions.includes('MANAGE_BRANCHES') ||
      (user.branchId && actions.includes('REQUEST_BRANCH_CLOSURE'))
    )
      links.push('branches');
    if (actions.includes('MANAGE_STAFF') || (user.branchId && actions.includes('REQUEST_STAFF')))
      links.push('staff');
    if (actions.includes('APPROVE_STAFF_RECOVERY')) links.push('approvals');
    if (actions.includes('MANAGE_OWN_SESSIONS')) links.push('security');
    return links;
  });

  constructor() {
    this.http.get<Staff>('/api/v1/me').subscribe({
      next: (staff) => {
        this.staff.set(staff);
        this.message.set('');
      },
      error: () => {
        this.failed.set(true);
        this.message.set('Staff access unavailable. Check activation with your manager.');
      },
    });
  }

  protected logout() {
    this.http.post('/auth/logout', {}).subscribe({
      next: () => {
        this.session.signedOut();
        location.replace('/access');
      },
      error: () => this.message.set('Sign-out failed. Please retry.'),
    });
  }
}
