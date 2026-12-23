import { ChangeDetectionStrategy, Component, computed, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { InputText } from 'primeng/inputtext';
import { ButtonModule } from 'primeng/button';
import { TableModule } from 'primeng/table';

@Component({
  selector: 'nb-directory',
  imports: [ReactiveFormsModule, InputText, ButtonModule, TableModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h2>Sample branches</h2>
    <form (submit)="$event.preventDefault(); search()" novalidate>
      <label for="branch">Branch name</label>
      <div class="flex flex-wrap gap-2">
        <input
          pInputText
          id="branch"
          [formControl]="name"
          [attr.aria-invalid]="invalid()"
          aria-describedby="hint"
          (input)="invalid.set(false)"
        />
        <button pButton type="submit">Search</button>
        <button pButton type="button" severity="secondary" (click)="clear()">Reset</button>
      </div>
      <div role="alert" id="hint">
        @if (invalid()) {
          Enter at least two letters.
        }
      </div>
    </form>
    <div role="status">{{ rows().length }} branches found</div>
    <p-table [value]="rows()">
      <ng-template #header
        ><tr>
          <th scope="col">Branch</th>
          <th scope="col">Code</th>
        </tr></ng-template
      >
      <ng-template #body let-row
        ><tr>
          <td>{{ row.name }}</td>
          <td>{{ row.code }}</td>
        </tr></ng-template
      >
      <ng-template #emptymessage
        ><tr>
          <td colspan="2">No matches. Try another name.</td>
        </tr></ng-template
      >
    </p-table>
  `,
  styles: `
    :host {
      display: block;
      max-width: 45rem;
    }
    input {
      min-width: 0;
      max-width: 100%;
      box-sizing: border-box;
    }
    [role='alert'] {
      color: light-dark(#aa2323, #ffb5ad);
    }
    [role='status'] {
      margin: 1rem 0 0.5rem;
    }
    label {
      display: block;
      margin-bottom: 0.4rem;
    }
  `,
})
export class Directory {
  protected readonly name = new FormControl('', {
    nonNullable: true,
    validators: Validators.pattern(/^[A-Za-z ]+$/),
  });
  protected readonly invalid = signal(false);
  private readonly query = signal('');
  private readonly branches = [
    { name: 'Cedar Park', code: 'NB01' },
    { name: 'Lake Road', code: 'NB02' },
    { name: 'West Park', code: 'NB03' },
  ];
  protected readonly rows = computed(() =>
    this.branches.filter((row) => row.name.toLowerCase().includes(this.query())),
  );
  protected search() {
    const text = this.name.value.trim();
    this.invalid.set(this.name.invalid || text.replaceAll(' ', '').length < 2);
    if (!this.invalid()) this.query.set(text.toLowerCase());
  }
  protected clear() {
    this.name.reset();
    this.invalid.set(false);
    this.query.set('');
  }
}
