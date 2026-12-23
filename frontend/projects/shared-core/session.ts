import { Injectable } from '@angular/core';
import { Subject } from 'rxjs';

@Injectable({ providedIn: 'root' })
export class Session {
  private readonly ended = new Subject<void>();
  readonly ended$ = this.ended.asObservable();

  // E02 can signal the same boundary on logout, revocation or identity change.
  end() {
    this.ended.next();
  }
}
