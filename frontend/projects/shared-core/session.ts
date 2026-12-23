import { DestroyRef, inject, Injectable } from '@angular/core';
import { Subject } from 'rxjs';

@Injectable({ providedIn: 'root' })
export class Session {
  private readonly ended = new Subject<void>();
  readonly ended$ = this.ended.asObservable();

  private readonly channel = typeof BroadcastChannel === 'undefined'
    ? null : new BroadcastChannel('nexus-portal-logout');

  constructor() {
    if (this.channel) {
      this.channel.onmessage = (event) => {
        if (event.data === 'logout') this.end();
      };
      inject(DestroyRef).onDestroy(() => this.channel?.close());
    }
  }

  signedOut() {
    this.channel?.postMessage('logout');
    this.end();
  }

  end() {
    this.ended.next();
  }
}
