import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, input, OnInit, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { forkJoin, of } from 'rxjs';
import type { Employee } from './staffing';

interface Transfer {
  id: string;
  employee_number: string;
  role_code: string;
  source: string;
  destination: string;
  destination_branch_id: string;
  stage: string;
  reason: string;
  failure_reason: string | null;
  version: number;
  live: boolean;
  maker: boolean;
  proposed: boolean;
}
interface Decision {
  action: string;
  reason: string | null;
  employee_number: string;
  decided_at: string;
}
interface Destination { id: string; branch_code: string; name: string }

const base = '/api/v1/staff/';

@Component({
  selector: 'nb-transfers',
  imports: [FormsModule],
  templateUrl: './transfers.html',
  styles: `
    fieldset { border: none; padding: 0; margin: 0; min-width: 0; }
    details { border-bottom: 1px solid #bdd2cc; padding: .8rem 0; overflow-wrap: anywhere; }
    summary { cursor: pointer; font-weight: 600; }
    label { display: block; margin: .7rem 0; }
    select, textarea { width: 100%; box-sizing: border-box; padding: .6rem; font: inherit; }
    button { padding: .7rem; border-radius: .4rem; background: #075649; color: white;
      border: 0; margin: .3rem .4rem .3rem 0; cursor: pointer; }
    button:disabled { opacity: .55; }
    .negative { background: #883522; }
  `,
})
export class Transfers implements OnInit {
  readonly employees = input.required<Employee[]>();
  readonly branch = input.required<string | null>();
  readonly changed = output<void>();
  readonly eligible = computed(() => this.employees().filter(person =>
    person.assignment && person.status === 'ACTIVE' && ['BO', 'TELLER'].includes(person.role_code)));
  readonly destinations = signal<Destination[]>([]);
  readonly rows = signal<Transfer[]>([]);
  readonly timeline = signal<Decision[]>([]);
  readonly selected = signal<string | null>(null);
  readonly busy = signal(false);
  readonly message = signal('');
  private readonly http = inject(HttpClient);
  employee = '';
  destination = '';
  reason = '';

  ngOnInit() { this.refresh(); }

  private failure = () => {
    this.busy.set(false);
    this.message.set('Could not confirm this action. Refresh and check the assignment and decision history.');
  };

  refresh() {
    this.busy.set(true);
    this.selected.set(null);
    forkJoin({
      rows: this.http.get<Transfer[]>(base + 'transfers'),
      destinations: this.branch() ? this.http.get<Destination[]>(base + 'destinations') : of([]),
    }).subscribe({
      next: data => {
        this.rows.set(data.rows);
        this.destinations.set(data.destinations);
        this.busy.set(false);
      }, error: this.failure,
    });
  }

  history(id: string) {
    this.busy.set(true);
    this.http.get<Decision[]>(base + 'transfers/' + id).subscribe({
      next: rows => {
        this.selected.set(id);
        this.timeline.set(rows);
        this.busy.set(false);
      }, error: this.failure,
    });
  }

  submit() {
    const person = this.eligible().find(p => p.id === this.employee);
    if (!person || !this.destination || !this.reason.trim()) return;
    this.send('employees/' + person.id + '/transfers', {
      assignment: person.assignment, destination: this.destination, reason: this.reason.trim(),
    });
  }

  act(row: Transfer, action: string, note: string) {
    if (action !== 'APPROVE' && !note.trim()) {
      this.message.set('Enter a reason for this decision.');
      return;
    }
    this.send('transfers/' + row.id + '/decision', {version: row.version, action, reason: note.trim()});
  }

  private send(path: string, body: object) {
    if (this.busy()) return;
    this.busy.set(true);
    this.http.post<{stage?: string}>(base + path, body).subscribe({
      next: result => {
        this.message.set(result.stage === 'FAILED' ? 'Transfer blocked. See the recorded reason below.'
          : result.stage === 'EXECUTED' ? 'Transferred. The employee must sign in again.' : 'Transfer request updated.');
        this.employee = this.destination = this.reason = '';
        this.changed.emit();
        this.refresh();
      }, error: this.failure,
    });
  }
}
