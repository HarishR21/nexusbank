import { Staffing } from './staffing';
import { Branches } from './branches';
import { HttpClient } from '@angular/common/http';
import { Session, SessionControls } from '@nb/core';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';

interface Staff {
  permittedActions: string[];
  employeeNumber: string;
  role: string;
  branchId: string | null;
}

@Component({
  selector: 'app-root',
  imports: [SessionControls, Branches, Staffing],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main>
      <strong>NexusBank · Employee portal</strong>
      @if (staff(); as employee) {
        <h1>{{ employee.role === 'OM' ? 'Operations Manager' : employee.role }} dashboard</h1>
        @if (employee.permittedActions.includes('MANAGE_BRANCHES')) {
          <p>Responsibilities include branch administration, staffing and independent approvals.</p>
        }
        <p>Employee ID · {{ employee.employeeNumber }}</p>
        <p>{{ employee.branchId ? 'Branch · ' + employee.branchId : employee.role === 'BM' ? 'Awaiting branch assignment' : 'Head office' }}</p>
        @if (employee.permittedActions.includes('MANAGE_BRANCHES') ||
             (employee.branchId && employee.permittedActions.includes('REQUEST_BRANCH_CLOSURE'))) {
          <nb-branches [operations]="employee.permittedActions.includes('MANAGE_BRANCHES')" />
        }
        @if (employee.permittedActions.includes('MANAGE_STAFF') ||
            (employee.branchId && employee.permittedActions.includes('REQUEST_STAFF'))) {
          <nb-staffing [operations]="employee.permittedActions.includes('MANAGE_STAFF')" [current]="employee.employeeNumber"
            [branch]="employee.branchId" />
        }
        @if (employee.permittedActions.includes('APPROVE_STAFF_RECOVERY')) {
          <h2>Authenticator recovery</h2>
          <p>Confirm the verified request independently before approving device removal.</p>
          <label for="request">Verified request ID</label>
          <input #request id="request" autocomplete="off" />
          <button (click)="approve(request.value.trim())">Approve recovery</button>
        }
        @if (employee.permittedActions.includes('MANAGE_OWN_SESSIONS')) {
          <nb-session-controls />
        }
        <button (click)="logout()">Sign out</button>
      } @else if (message()) {
        <a href="/auth/login">Sign in again</a>
      }
      <p role="status">{{ message() }}</p>
    </main>
  `,
  styles: `
    main { max-width: 42rem; margin: 10vh auto; padding: 2rem; background: white; color: #12344a; }
    strong { color: #006755; }
    button, input, a { display: block; margin: 1rem 0; padding: 0.75rem; }
    input { width: 90%; }
    button { color: white; background: #075649; border: 0; border-radius: 0.4rem; }
  `,
})
export class Access {
  private readonly http = inject(HttpClient);
  private readonly session = inject(Session);
  protected readonly staff = signal<Staff | null>(null);
  protected readonly message = signal('Checking staff access…');

  constructor() {
    this.http.get<Staff>('/api/v1/me').subscribe({
      next: (staff) => {
        this.staff.set(staff);
        this.message.set('');
      },
      error: () => this.message.set('Staff access unavailable. Check activation with your manager.'),
    });
  }

  protected approve(id: string) {
    if (!/^[0-9a-f-]{36}$/i.test(id)) return this.message.set('Enter a valid request ID.');
    this.http.post('/api/v1/staff-recoveries/' + id + '/approve', {}).subscribe({
      next: () => this.message.set('Recovery approved. A new setup invitation was sent.'),
      error: () => this.message.set('Recovery could not be confirmed. Check with operations.'),
    });
  }

  protected logout() {
    this.http.post('/auth/logout', {}).subscribe({
      next: () => this.session.signedOut(),
      error: () => this.message.set('Sign-out failed. Please retry.'),
    });
  }
}
