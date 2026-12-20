import { FormControl, FormGroup, Validators } from '@angular/forms';
import { signalStore, withProps } from '@ngrx/signals';

export const Draft = signalStore(
  withProps(() => ({
    form: new FormGroup({
      recipient: new FormControl('', { nonNullable: true, validators: Validators.required }),
      amount: new FormControl('', {
        nonNullable: true,
        validators: [
          Validators.required,
          Validators.min(0.01),
          Validators.pattern(/^(0|[1-9][0-9]{0,11})[.][0-9]{2}$/),
        ],
      }),
    }),
  })),
);
