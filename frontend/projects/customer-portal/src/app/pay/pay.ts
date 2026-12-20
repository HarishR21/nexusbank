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
  `,
  styleUrl: './pay.scss',
})
export class Pay {}

@Component({
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule],
  template: `
    <form [formGroup]="form" (ngSubmit)="review()">
      <label
        >Recipient
        <select formControlName="recipient">
          <option value="">Select a sample recipient</option>
          <option>Cedar Books</option>
          <option>Lake Cafe</option>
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
      @if (form.touched && form.invalid) {
        <div role="alert">Choose a recipient and enter a valid amount.</div>
      }
      <footer>
        <button>Review</button><button type="button" (click)="form.reset()">Cancel</button>
      </footer>
    </form>
  `,
  styleUrl: './pay.scss',
})
export class Details {
  protected readonly form = inject(Draft).form;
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
    @if (form.valid) {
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
  protected readonly form = inject(Draft).form;
  private readonly router = inject(Router);
  protected finish() {
    this.form.reset();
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
