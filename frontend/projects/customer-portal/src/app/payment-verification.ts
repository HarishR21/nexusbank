import { Component, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { CurrencyPipe } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { timer } from 'rxjs';
import { PortalError } from '@nb/core';

interface Challenge {
  challengeId: string;
  operationId: string;
  action: string;
  amount: number | null;
  destination: string;
  expiresAt: string;
  resendAt: string;
}

@Component({
  selector: 'nb-payment-verification',
  imports: [CurrencyPipe],
  template: `
    <section>
      <h2>Verify an instruction</h2>
      @if (challenge(); as current) {
        <p>
          {{ current.amount === null ? 'Register beneficiary' : (current.amount | currency: 'INR') }}
          · {{ current.destination }}
        </p>
        <small>Reference {{ current.operationId }}</small>
        @if (seconds(current.expiresAt) > 0) {
          <p>Check the details in your email. Code expires in {{ seconds(current.expiresAt) }}s.</p>
          <label for="payment-code">Six-digit code</label>
          <input #code id="payment-code" type="password" autocomplete="one-time-code"
            inputmode="numeric" maxlength="6" />
          <button [disabled]="busy()" (click)="verify(current, code.value); code.value = ''">Verify</button>
          <button [disabled]="busy() || seconds(current.resendAt) > 0"
            (click)="send(current.operationId, current.action, current.challengeId); code.value = ''">
            Resend {{ seconds(current.resendAt) ? 'in ' + seconds(current.resendAt) + 's' : '' }}
          </button>
        } @else {
          <p>The code has expired. Request a new one.</p>
        }
        <button [disabled]="busy()" (click)="challenge.set(null); message.set('')">Back</button>
      } @else {
        <label for="operation">Pending instruction reference</label>
        <input #operation id="operation" placeholder="Operation ID" />
        <select #action aria-label="Instruction type">
          <option value="TRANSFER">Transfer</option>
          <option value="REGISTER_BENEFICIARY">Register beneficiary</option>
        </select>
        <button [disabled]="busy()" (click)="send(operation.value.trim(), action.value)">Email a code</button>
      }
      <p role="status">{{ message() }}</p>
    </section>
  `,
  styles: `
    section { border-block: 1px solid #ccd7da; margin: 1rem 0; padding: 0.75rem 0; }
    input, select, button { padding: 0.7rem; border-radius: 0.45rem; font: inherit; }
    input { display: block; width: 100%; box-sizing: border-box; margin: 0.6rem 0; }
    button { background: var(--accent); color: white; border: none; margin: 0.35rem; cursor: pointer; }
    button:disabled { opacity: 0.55; cursor: default; }
    small { overflow-wrap: anywhere; }
  `,
})
export class PaymentVerification {
  private readonly http = inject(HttpClient);
  private readonly url = '/api/v1/transaction-challenges';
  private readonly now = signal(Date.now());
  protected readonly challenge = signal<Challenge | null>(null);
  protected readonly busy = signal(false);
  protected readonly message = signal('');

  constructor() {
    timer(0, 1000).pipe(takeUntilDestroyed()).subscribe(() => this.now.set(Date.now()));
  }

  protected seconds(time: string) {
    return Math.max(0, Math.ceil((Date.parse(time) - this.now()) / 1000));
  }

  protected send(operationId: string, action: string, previous?: string) {
    if (this.busy()) return;
    if (!/^[0-9a-f-]{36}$/i.test(operationId)) {
      this.message.set('Enter a pending instruction reference.');
      return;
    }
    this.busy.set(true);
    const target = previous ? this.url + '/' + previous + '/resend' : this.url;
    this.http.post<Challenge>(target, previous ? {} : { operationId, action }).subscribe({
      next: (receipt) => {
        this.challenge.set(receipt);
        this.message.set('Use the latest code sent to your verified email.');
        this.busy.set(false);
      },
      error: (error: PortalError) => this.failure(error),
    });
  }

  protected verify(current: Challenge, code: string) {
    if (this.busy()) return;
    if (!/^[0-9]{6}$/.test(code)) {
      this.message.set('Enter all six digits.');
      return;
    }
    this.busy.set(true);
    this.http.post<{ verified: boolean; attemptsRemaining: number }>(
      this.url + '/' + current.challengeId + '/verify', { code },
    ).subscribe({
      next: (result) => {
        this.busy.set(false);
        if (result.verified || !result.attemptsRemaining) this.challenge.set(null);
        this.message.set(result.verified
          ? 'Instruction verified. No funds have moved.'
          : 'Incorrect code. Attempts left: ' + result.attemptsRemaining);
      },
      error: (error: PortalError) => this.failure(error),
    });
  }

  private failure(error: PortalError) {
    this.busy.set(false);
    if ([403, 409, 410].includes(error.status)) this.challenge.set(null);
    const messages: Record<number, string> = {
      403: 'This instruction is unavailable.',
      409: 'This instruction changed or was already verified. Review it before continuing.',
      410: 'Code expired. Request a new one.',
      429: 'Attempt limit reached. Please wait before trying again.',
    };
    this.message.set(messages[error.status] ?? error.message);
  }
}
