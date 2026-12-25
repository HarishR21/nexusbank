import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, ElementRef, effect, inject, input, signal, viewChild } from '@angular/core';
import type Viewer from 'bpmn-js/lib/Viewer';
import type Canvas from 'diagram-js/lib/core/Canvas';

interface RequestItem {
  id: string;
  reference: string;
  previous_id: string | null;
  mine: boolean;
  revision: number;
  task: string | null;
  node: string;
  kind: string;
  owner: string | null;
  role: string;
  eligible: boolean;
  live: boolean;
  editable: boolean;
  returned_task: string | null;
  reminded: boolean;
  escalated: boolean;
  evidence: string;
  submitted_by: string;
  submitted: string;
  deadline: string;
  status: string;
  retryable: boolean;
  attempt: number;
  execution: string | null;
  failure: string | null;
}
interface Entry {
  actor: string;
  action: string;
  recipient: string | null;
  reason: string;
  recorded: string;
  node: string;
}
interface Attempt {
  attempt: number;
  recorded: string;
  actor: string | null;
  outcome: string;
  failure: string | null;
  reason: string | null;
}
interface Detail { item: RequestItem; events: Entry[]; diagram: string; attempts: Attempt[] }

const base = '/api/v1/staff/approvals';

@Component({
  selector: 'nb-approvals',
  imports: [DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './approvals.html',
  styles: `
    :host { display:block; margin-block:2rem; overflow-wrap:anywhere }
    nav { display:flex; flex-wrap:wrap; gap:.5rem }
    [aria-pressed=true] { outline: 2px solid currentColor; outline-offset:2px }
    article { padding:1rem; border:1px solid #98abae; border-radius:.6rem; margin-top:1rem }
    .diagram { height:200px; background:white; overflow:hidden }
    .diagram ::ng-deep .djs-element .djs-visual > rect { fill:#e5e7eb !important }
    .diagram ::ng-deep .current .djs-visual > rect { fill:#fcd34d !important }
    .diagram ::ng-deep .done .djs-visual > rect { fill:#86efac !important }
    .diagram ::ng-deep .rejected .djs-visual > rect { fill:#fca5a5 !important }
  `,
})
export class Approvals {
  employee = input.required<string>();
  operations = input.required<boolean>();
  private http = inject(HttpClient);
  private diagram = viewChild<ElementRef<HTMLElement>>('diagram');
  readonly queues = ['Pending', 'Submitted', 'Corrections', 'Partial', 'Escalations', 'History', 'Failed'];
  queue = signal('Pending');
  page = signal(0);
  rows = signal<RequestItem[]>([]);
  detail = signal<Detail | null>(null);
  busy = signal(false);
  message = signal('');
  unavailable = signal(false);

  constructor() {
    effect(cleanup => {
      const host = this.diagram()?.nativeElement;
      const detail = this.detail();
      if (!host || !detail) return;
      let viewer: Viewer | undefined;
      let disposed = false;
      cleanup(() => { disposed = true; viewer?.destroy(); });
      this.unavailable.set(false);
      import('bpmn-js/lib/Viewer').then(async module => {
        if (disposed) return;
        viewer = new module.default({ container: host });
        await viewer.importXML(detail.diagram);
        if (disposed) return;
        const canvas = viewer.get<Canvas>('canvas');
        canvas.zoom('fit-viewport');
        for (const entry of detail.events) {
          if (entry.action === 'APPROVE') canvas.addMarker(entry.node, 'done');
          if (entry.action === 'REJECT') canvas.addMarker(entry.node, 'rejected');
        }
        if (detail.item.live) canvas.addMarker(detail.item.node, 'current');
      }).catch(() => { if (!disposed) this.unavailable.set(true); });
    });
    this.load();
  }

  load(queue = this.queue(), page = this.page(), message = '') {
    if (this.busy()) return;
    this.busy.set(true);
    this.detail.set(null);
    this.rows.set([]);
    this.message.set(message);
    this.queue.set(queue);
    this.page.set(page);
    this.http.get<RequestItem[]>(base, { params: { status: queue.toUpperCase(), page } }).subscribe({
      next: rows => { this.rows.set(rows); this.busy.set(false); },
      error: () => { this.busy.set(false); this.message.set('Unable to load approvals. Refresh to retry.'); },
    });
  }

  inspect(id: string) {
    this.busy.set(true);
    this.detail.set(null);
    this.message.set('');
    this.http.get<Detail>(base + '/' + id).subscribe({
      next: data => { this.detail.set(data); this.busy.set(false); },
      error: () => { this.busy.set(false); this.message.set('Unable to open this request. Refresh the queue.'); },
    });
  }

  retry(item: RequestItem, reason: string) {
    if (this.busy() || !item.retryable || !reason.trim()) return;
    this.busy.set(true);
    this.http.post<{ execution: string }>(base + '/' + item.id + '/retry', {
      revision: item.revision, attempt: item.attempt, reason: reason.trim(),
    }).subscribe({
      next: result => {
        this.busy.set(false);
        this.load(this.queue(), this.page(), result.execution === 'EXECUTED'
          ? 'Transfer completed. The employee must sign in again.'
          : 'Transfer remains blocked. Inspect the latest attempt before retrying.');
      },
      error: () => {
        this.busy.set(false);
        this.load(this.queue(), this.page(), 'Retry could not be confirmed. Check History before taking further action.');
      },
    });
  }

  act(item: RequestItem, action: string, reason = '', recipient = '') {
    if (this.busy()) return;
    this.busy.set(true);
    const revision = { task: item.task ?? item.returned_task, revision: item.revision };
    const revising = action === 'REVISE';
    const body = revising
      ? { ...revision, amendment: reason.trim(), destination: recipient.trim() }
      : { ...revision, action, reason: reason.trim(), recipient: recipient.trim() };
    this.http.post(base + '/' + item.id + (revising ? '/revisions' : ''), body).subscribe({
      next: () => {
        this.busy.set(false);
        if (action === 'CLAIM') this.inspect(item.id);
        else if (revising) this.load('Submitted', 0, 'Submitted a new revision for independent review.');
        else this.load(this.queue(), this.page(), 'Action recorded. Check History for the outcome.');
      },
      error: error => {
        this.busy.set(false);
        this.load(this.queue(), this.page(), error.status === 409
          ? 'The task changed or could not be assigned. Review the refreshed queue.'
          : 'Could not confirm the action. Check the request history before retrying.');
      },
    });
  }
}
