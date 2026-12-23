import { inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Session } from '@nb/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import { EMPTY, catchError, pipe, switchMap, tap, timer } from 'rxjs';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import {
  signalStore,
  withProps,
  withState,
  withMethods,
  withHooks,
  patchState,
} from '@ngrx/signals';

const initial = { query: '', matches: [] as string[], loading: false, failed: false };
export const Draft = signalStore(
  withState(initial),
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

  withMethods((store, http = inject(HttpClient)) => {
    const search = rxMethod<string>(
      pipe(
        switchMap((query) => {
          store.form.controls.recipient.reset();
          const term = query.trim().toLowerCase();
          patchState(store, { ...initial, query, loading: term.length >= 2 });
          if (term.length < 2) return EMPTY;
          // Cancel both the debounce and an active GET on every keystroke.
          return timer(250).pipe(
            switchMap(() => http.get<string[]>('/sample-recipients.json')),
            tap((names) =>
              patchState(store, {
                loading: false,
                matches: names.filter((name) => name.toLowerCase().includes(term)),
              }),
            ),
            catchError(() => {
              patchState(store, { loading: false, failed: true });
              return EMPTY;
            }),
          );
        }),
      ),
    );
    return {
      search,
      reset() {
        search('');
        store.form.reset();
      },
    };
  }),
  withHooks({
    onInit(store) {
      inject(Session)
        .ended$.pipe(takeUntilDestroyed())
        .subscribe(() => store.reset());
    },
  }),
);
