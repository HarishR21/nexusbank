import { DOCUMENT, DestroyRef, Injectable, inject, signal } from '@angular/core';
import { Appearance, appearance } from '@nb/utils';

@Injectable({ providedIn: 'root' })
export class Theme {
  private readonly root = inject(DOCUMENT).documentElement;
  private readonly media = window.matchMedia?.('(prefers-color-scheme: dark)');
  private readonly preference = signal<Appearance>('system');
  readonly mode = this.preference.asReadonly();

  constructor() {
    try {
      this.preference.set(appearance(localStorage.getItem('nb-theme')));
    } catch {
      // Storage may be disabled.
    }
    this.apply();
    this.media?.addEventListener('change', this.apply);
    inject(DestroyRef).onDestroy(() => this.media?.removeEventListener('change', this.apply));
  }

  select(value: string) {
    this.preference.set(appearance(value));
    this.apply();
    try {
      localStorage.setItem('nb-theme', this.mode());
    } catch {
      // Keep the selection for this tab.
    }
  }

  private readonly apply = () => {
    const dark = this.mode() === 'dark' || (this.mode() === 'system' && !!this.media?.matches);
    this.root.classList.toggle('nb-dark', dark);
  };
}
export { PortalError, providePortalHttp } from './http';
export { confirmTransfer } from './confirmed-transfer';
export { Session } from './session';
export { provideAccessRoutes, SessionControls } from './security';
