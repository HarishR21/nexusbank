import { Session } from '@nb/core';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ReactiveFormsModule } from '@angular/forms';
import { Router, RouterLink, RouterOutlet, Routes } from '@angular/router';
import { Draft } from './draft';

@Component({
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterOutlet],
  providers: [Draft],
  template: `
    <h1>Pay</h1>
    <p>Practice with sample recipients. No money will move.</p>
    <section>
      <h2 tabindex="-1" #heading>Transfer preview</h2>
      <router-outlet (activate)="heading.focus()" />
    </section>
    <button type="button" (click)="end()">End preview session</button>
  `,
  styleUrl: './pay.scss',
})
export class Pay {
  private readonly session = inject(Session);
  private readonly router = inject(Router);
  protected end() {
    this.session.end();
    void this.router.navigateByUrl('/home');
  }
}

@Component({
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule],
  template: `
    <form [formGroup]="form" (ngSubmit)="review()">
      <label
        >Find a sample recipient
        <input
          #term
          type="search"
          [value]="draft.query()"
          (input)="draft.search(term.value)"
          placeholder="Try Cedar"
          aria-describedby="search-info"
        />
      </label>
      <div id="search-info" role="status">
        @if (draft.loading()) {
          Searching...
        } @else if (draft.failed()) {
          Search unavailable.
          <button type="button" (click)="draft.search(draft.query())">Retry</button>
        } @else if (draft.query().trim().length < 2) {
          Enter at least two characters.
        } @else if (!draft.matches().length) {
          No recipients found.
        } @else {
          {{ draft.matches().length }} matches
        }
      </div>
      <label
        >Recipient
        <select formControlName="recipient">
          <option value="">Select a sample recipient</option>
          @for (name of draft.matches(); track name) {
            <option [value]="name">{{ name }}</option>
          }
        </select>
      </label>
      <label
        >Amount (INR)
        <input
          inputmode="decimal"
          formControlName="amount"
          placeholder="0.00"
          aria-describedby="amount-help"
        />
      </label>
      <small id="amount-help">Enter a positive amount with two decimal places.</small>
      @if (form.controls.amount.touched && form.invalid) {
        <div role="alert">Choose a recipient and enter a valid amount.</div>
      }
      <footer>
        <button>Review</button><button type="button" (click)="draft.reset()">Cancel</button>
      </footer>
    </form>
  `,
  styleUrl: './pay.scss',
})
export class Details {
  protected readonly draft = inject(Draft);
  protected readonly form = this.draft.form;
  private readonly router = inject(Router);
  protected review() {
    this.form.markAllAsTouched();
    if (this.form.valid) void this.router.navigateByUrl('/pay/review');
  }
}

@Component({
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink],
  template: `
    @if (draft.matches().length && form.valid) {
      <p>
        Recipient <strong>{{ form.controls.recipient.value }}</strong>
      </p>
      <p>
        Amount <strong>INR {{ form.controls.amount.value }}</strong>
      </p>
      <footer>
        <a routerLink="/pay">Edit</a><button (click)="finish()">Finish preview</button>
      </footer>
    } @else {
      <p>No draft to review.</p>
      <a routerLink="/pay">Start a preview</a>
    }
  `,
  styleUrl: './pay.scss',
})
export class Review {
  protected readonly draft = inject(Draft);
  protected readonly form = this.draft.form;
  private readonly router = inject(Router);
  protected finish() {
    this.draft.reset();
    void this.router.navigateByUrl('/pay');
  }
}

export const payRoutes: Routes = [
  {
    path: '',
    component: Pay,
    children: [
      { path: '', component: Details },
      { path: 'review', component: Review, title: 'Review | NexusBank Customer' },
    ],
  },
];
