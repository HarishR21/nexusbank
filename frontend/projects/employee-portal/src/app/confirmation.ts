import { Component, ElementRef, signal, viewChild } from '@angular/core';

@Component({
  selector: 'nb-confirmation',
  template: `
    <dialog #modal aria-labelledby="confirmation-title" (cancel)="dismiss()">
      <h2 id="confirmation-title">Confirm change</h2>
      <p>{{ message() }}</p>
      <footer>
        <button autofocus (click)="dismiss()">Cancel</button>
        <button class="confirm" (click)="accept()">Confirm change</button>
      </footer>
    </dialog>
  `,
  styles: `
    dialog { width:min(90%,28rem); border:none; border-radius:1rem; padding:1.6rem;
      color:var(--ink); background:var(--surface); box-shadow:0 1rem 4rem #081c3640 }
    dialog::backdrop { background:#0d253a99 }
    footer { display:flex; justify-content:flex-end; flex-wrap:wrap; gap:.6rem; margin-top:1.5rem }
    button.confirm { background:#9b3429 }
  `,
})
export class Confirmation {
  private readonly modal = viewChild.required<ElementRef<HTMLDialogElement>>('modal');
  protected readonly message = signal('');
  private action?: () => void;

  ask(message: string, action: () => void) {
    this.message.set(message);
    this.action = action;
    this.modal().nativeElement.showModal();
  }

  protected dismiss() {
    this.action = undefined;
    this.modal().nativeElement.close();
  }

  protected accept() {
    const action = this.action;
    this.dismiss();
    action?.();
  }
}
