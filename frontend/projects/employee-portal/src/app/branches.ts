import { Confirmation } from './confirmation';
import { HttpClient } from '@angular/common/http';
import { Component, inject, input, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { forkJoin, Observable, of } from 'rxjs';

interface Branch {
  id: string;
  branch_code: string;
  ifsc_code: string;
  name: string;
  address: string;
  city: string;
  state: string;
  postal_code: string;
  status: string;
  version: number;
  appointment: string | null;
  employee_number: string | null;
}
interface Detail {
  branch: Branch;
  history: { new_status: string; reason: string; changed_at: string }[];
}
interface Checklist {
  requests: { id: string; reason: string; decision: string | null; decision_reason: string | null }[];
  blockers: { kind: string; remaining: number }[];
}
interface Manager { id: string; employee_number: string }
const base = '/api/v1/branches';

@Component({
  selector: 'nb-branches',
  imports: [Confirmation, FormsModule],
  templateUrl: './branches.html',
  styles: `
    section { border-block: 1px solid #c7d9d5; padding-block: 1rem; }
    nav, .fields { display: flex; flex-wrap: wrap; align-items: end; gap: .75rem; margin: 1rem 0; }
    label { flex: 1 1 12rem; font-weight: 600; }
    input, select, button { font: inherit; border-radius: .4rem; padding: .65rem; }
    input, select { display: block; width: 100%; box-sizing: border-box; border: 1px solid #829da5; }
    button { background: #075649; color: white; border: 0; cursor: pointer; }
    button:disabled { opacity: .55; cursor: default; }
    .row { width: 100%; display: flex; justify-content: space-between; text-align: left;
      background: #eef6f5; color: #12344a; margin-block: .35rem; gap: 1rem; }
    .row:hover { background: #d8ebe6; }
    .danger { background: #92332b; }
    fieldset { padding: 0; border: none; margin: 0; min-width: 0; }
  `,
})
export class Branches {
  readonly operations = input.required<boolean>();
  private readonly confirmation = viewChild.required(Confirmation);
  private readonly http = inject(HttpClient);
  readonly rows = signal<Branch[]>([]);
  readonly selected = signal<Detail | null>(null);
  readonly checklist = signal<Checklist | null>(null);
  readonly managers = signal<Manager[]>([]);
  readonly busy = signal(false);
  readonly message = signal('');
  readonly editing = signal(false);
  page = 0;
  city = '';
  status = '';
  manager = '';
  reason = '';
  fields = { name: '', address: '', city: '', state: '', postalCode: '' };

  constructor() {
    this.load();
  }

  private failure = () => {
    this.busy.set(false);
    this.message.set('Unable to confirm this action. Refresh the branch and check access and outstanding work.');
  };

  load(page = 0, open?: string) {
    this.busy.set(true);
    this.editing.set(false);
    this.selected.set(null);
    this.checklist.set(null);
    this.rows.set([]);
    this.http.get<Branch[]>(base, { params: { page, city: this.city.trim(), status: this.status } })
      .subscribe({
        next: rows => {
          this.page = page;
          this.rows.set(rows);
          this.busy.set(false);
          if (open) this.show(open);
        },
        error: this.failure,
      });
  }

  show(id: string) {
    this.editing.set(false);
    this.busy.set(true);
    this.selected.set(null);
    const path = base + '/' + id;
    forkJoin({
      detail: this.http.get<Detail>(path),
      checklist: this.http.get<Checklist>(path + '/closure-checklist'),
      managers: this.operations() ? this.http.get<Manager[]>(base + '/eligible-managers') : of([]),
    }).subscribe({
      next: data => {
        this.selected.set(data.detail);
        this.checklist.set(data.checklist);
        this.managers.set(data.managers);
        this.manager = this.reason = '';
        this.busy.set(false);
      },
      error: this.failure,
    });
  }

  edit(branch?: Branch) {
    if (!branch) this.selected.set(null);
    this.fields = {
      name: branch?.name ?? '', address: branch?.address ?? '', city: branch?.city ?? '',
      state: branch?.state ?? '', postalCode: branch?.postal_code ?? '',
    };
    this.editing.set(true);
  }

  save() {
    const branch = this.selected()?.branch;
    this.busy.set(true);
    const call: Observable<void | { id: string }> = branch
      ? this.http.patch<void>(base + '/' + branch.id, { ...this.fields, version: branch.version })
      : this.http.post<{ id: string }>(base, this.fields);
    call.subscribe({
      next: result => {
        this.message.set('Branch saved.');
        this.load(this.page, result ? result.id : branch?.id);
      },
      error: this.failure,
    });
  }

  act(action: string, extra = {}) {
    const branch = this.selected()?.branch;
    if (!branch || !this.reason.trim() || this.busy()) return;
    if (action === 'close') {
      this.confirmation().ask('Permanently close ' + branch.name + ' and end its manager assignment?', () =>
        this.execute(branch, action, extra));
      return;
    }
    this.execute(branch, action, extra);
  }

  private execute(branch: Branch, action: string, extra: object) {
    this.busy.set(true);
    this.http.post(base + '/' + branch.id + '/' + action, {
      version: branch.version, reason: this.reason.trim(), ...extra,
    }).subscribe({
      next: () => {
        this.message.set('Branch updated.');
        this.load(this.page, branch.id);
      },
      error: this.failure,
    });
  }
}
