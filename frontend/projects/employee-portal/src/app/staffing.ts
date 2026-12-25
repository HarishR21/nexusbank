import { Confirmation } from './confirmation';
import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, input, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { Transfers } from './transfers';

interface RequestRow {
  id: string; role_code: string; first_name: string; last_name: string; branch_code: string | null;
  email: string; mobile: string; joining_date: string; designation: string; status: string;
  activation_status: string | null; comment: string | null;
}
export interface Employee {
  assignment: string | null;
  id: string; employee_number: string; email: string; role_code: string;
  branch_code: string | null; status: string; version: number;
}
const base = '/api/v1/staff/';
const empty = () => ({firstName: '', lastName: '', email: '', mobile: '', role: '', joiningDate: '', designation: ''});

@Component({
  selector: 'nb-staffing',
  imports: [Confirmation, FormsModule, Transfers],
  template: `
    <nb-confirmation />
    <h2>Staff appointments</h2>
    <p role="status">{{ busy() ? 'Updating staff…' : message() }}</p>
    <fieldset [disabled]="busy()">
      <details>
        <summary>New appointment</summary>
        <form #form="ngForm" (ngSubmit)="submit()">
          <label>First name<input name="first" required maxlength="80" [(ngModel)]="app.firstName" /></label>
          <label>Last name<input name="last" required maxlength="80" [(ngModel)]="app.lastName" /></label>
          <label>Work email<input name="email" type="email" required email [(ngModel)]="app.email" /></label>
          <label>Mobile<input name="mobile" required pattern="[+]?[0-9]{10,15}" [(ngModel)]="app.mobile" /></label>
          <label>Designation<input name="designation" required maxlength="100" [(ngModel)]="app.designation" /></label>
          <label>Joining date<input name="joining" type="date" required [(ngModel)]="app.joiningDate" /></label>
          <label>Fixed role
            <select name="role" required [(ngModel)]="app.role">
              <option value="">Choose role</option>
              @for (role of operations() ? ['BM','OM','AUDITOR','RISK_ANALYST'] : ['BO','TELLER']; track role) {
                <option>{{ role }}</option>
              }
            </select>
          </label>
          <button [disabled]="form.invalid">{{ operations() && app.role !== 'OM' ? 'Appoint and invite' : 'Submit for approval' }}</button>
        </form>
      </details>
      <button (click)="load()">Refresh staff</button>
      <h3>Appointment requests</h3>
      @for (row of requests(); track row.id) {
        <details>
          <summary>{{ row.first_name }} {{ row.last_name }} · {{ row.role_code }} · {{ row.status }}</summary>
          <p>{{ row.branch_code || 'Central appointment' }} · {{ row.designation }} · {{ row.joining_date }}</p>
          <p>{{ row.email }} · {{ row.mobile }}</p>
          <p>{{ row.comment }} {{ row.activation_status }}</p>
          @if (operations() && row.status === 'PENDING') {
            <p>Review this request in Approvals.</p>
          }
          @if (operations() && row.status === 'APPROVED' && !row.activation_status) {
            <button (click)="send('requests/'+row.id+'/retry', {})">Retry invitation</button>
          }
        </details>
      } @empty { <p>No requests in scope.</p> }
      <h3>Staff directory</h3>
      <nav aria-label="Staff directory filters">
        <label>Find staff<input type="search" placeholder="Email, ID, role or branch" [ngModel]="query()" (ngModelChange)="query.set($event); page.set(0)" /></label>
        <label>Status<select [ngModel]="filter()" (ngModelChange)="filter.set($event); page.set(0)">
          <option value="">All statuses</option>
          @for (item of statuses(); track item) { <option>{{ item }}</option> }
        </select></label>
        <label>Sort by<select [ngModel]="sort()" (ngModelChange)="sort.set($event); page.set(0)">
          <option value="employee_number">Employee ID</option><option value="email">Email</option><option value="role_code">Role</option>
        </select></label>
      </nav>
      <p role="status">{{ filtered().length }} employees</p>
      @for (row of filtered().slice(page()*10, page()*10+10); track row.id) {
        <details>
          <summary>{{ row.email }} · {{ row.role_code }} <span class="badge">{{ row.status }}</span></summary>
          <p>{{ row.employee_number }} · {{ row.branch_code || 'No retail assignment' }}</p>
          @if (operations() && row.employee_number !== current() &&
               ['ACTIVE','SUSPENDED','INVITATION_PENDING'].includes(row.status)) {
            <label>Reason<input #reason maxlength="500" /></label>
            @if (row.status === 'ACTIVE') {
              <button (click)="change(row,'SUSPENDED',reason.value)">Suspend</button>
            } @else if (row.status === 'SUSPENDED') {
              <button (click)="change(row,'ACTIVE',reason.value)">Reinstate</button>
            }
            <button (click)="change(row,'RESIGNED',reason.value)">Record resignation</button>
            <button (click)="change(row,'TERMINATED',reason.value)">Terminate</button>
          }
        </details>
      } @empty { @if (!busy()) { <p>No employees match these filters.</p> } }
      @if (filtered().length > 10 || page()) {
        <nav aria-label="Staff directory pages">
          <button [disabled]="!page()" (click)="page.set(page()-1)">Previous</button>
          Page {{ page()+1 }}
          <button [disabled]="(page()+1)*10 >= filtered().length" (click)="page.set(page()+1)">Next</button>
        </nav>
      }
    </fieldset>
    <nb-transfers [branch]="branch()" [employees]="employees()" (changed)="load()" />
  `,
  styles: `
    fieldset { border: none; padding: 0; min-width: 0; }
    details { border-bottom: 1px solid #cadbd7; padding: .8rem 0; overflow-wrap: anywhere; }
    summary { cursor: pointer; font-weight: 600; }
    form { display: grid; gap: .8rem; grid-template-columns: repeat(auto-fit,minmax(14rem,1fr)); padding: 1rem 0; }
    input, select { display: block; padding: .6rem; width: 100%; box-sizing: border-box; border: 1px solid #789699; }
    button { border: none; border-radius: .4rem; padding: .7rem; color: white; background: #075649; margin: .6rem .4rem 0 0; }
    button:disabled { opacity: .55; }
  `,
})
export class Staffing {
  readonly operations = input.required<boolean>();
  readonly current = input.required<string>();
  readonly branch = input.required<string | null>();
  private readonly confirmation = viewChild.required(Confirmation);
  private readonly http = inject(HttpClient);
  readonly requests = signal<RequestRow[]>([]);
  readonly employees = signal<Employee[]>([]);
  readonly query = signal('');
  readonly filter = signal('');
  readonly sort = signal<'email' | 'employee_number' | 'role_code'>('employee_number');
  readonly page = signal(0);
  readonly statuses = computed(() => [...new Set(this.employees().map(row => row.status))].sort());
  readonly filtered = computed(() => {
    const key = this.sort();
    const term = this.query().trim().toLowerCase();
    return this.employees().filter(row => (!this.filter() || row.status === this.filter()) &&
      [row.employee_number, row.email, row.role_code, row.branch_code].join(' ').toLowerCase().includes(term))
      .sort((a,b) => a[key].localeCompare(b[key], undefined, {numeric: true}));
  });
  readonly message = signal('');
  readonly busy = signal(false);
  app = empty();

  constructor() { this.load(); }

  private failure = () => {
    this.busy.set(false);
    this.message.set('Could not confirm this action. Refresh and check permissions, active managers and duplicate appointments.');
  };

  load() {
    this.busy.set(true);
    forkJoin({
      requests: this.http.get<RequestRow[]>(base + 'requests'),
      employees: this.http.get<Employee[]>(base + 'employees'),
    }).subscribe({
      next: result => {
        this.requests.set(result.requests);
        this.employees.set(result.employees);
        this.busy.set(false);
      }, error: this.failure,
    });
  }

  submit() { this.send('requests', this.app); }


  change(row: Employee, target: string, reason: string) {
    if (!reason.trim()) return this.message.set('Enter a status change reason.');
    this.confirmation().ask('Change ' + row.email + ' to ' + target + '? Reason: ' + reason.trim(), () => {
      this.send('employees/' + row.id + '/status', {target, reason, version:row.version});
    });
  }

  send(path: string, body: object) {
    if (this.busy()) return;
    this.busy.set(true);
    this.http.post(base + path, body).subscribe({
      next: () => {
        if (path === 'requests') this.app = empty();
        this.message.set('Request processed. Review the updated status and any outstanding invitations.');
        this.load();
      }, error: this.failure,
    });
  }
}
