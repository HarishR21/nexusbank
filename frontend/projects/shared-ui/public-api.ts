import { LucideSun } from '@lucide/angular';
import { providePrimeNG } from 'primeng/config';
import base from '@primeuix/themes/aura/base';
import button from '@primeuix/themes/aura/button';
import inputtext from '@primeuix/themes/aura/inputtext';
import datatable from '@primeuix/themes/aura/datatable';
import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { Appearance, appearances } from '@nb/utils';

@Component({
  imports: [LucideSun],
  selector: 'nb-appearance',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <label class="inline-flex items-center gap-2"
      ><svg lucideSun aria-hidden="true"></svg>Appearance
      <select #choice [value]="mode()" (change)="selected.emit(choice.value)">
        @for (name of options; track name) {
          <option [value]="name" [selected]="mode() === name">{{ name }}</option>
        }
      </select>
    </label>
  `,
  styles:
    'select {font: inherit; padding: .45rem; border-radius: .4rem; text-transform: capitalize;}',
})
export class AppearancePicker {
  readonly mode = input.required<Appearance>();
  readonly selected = output<string>();
  protected readonly options = appearances;
}

export function provideControls() {
  return providePrimeNG({
    theme: {
      preset: { ...base, components: { button, inputtext, datatable } },
      options: { darkModeSelector: '.nb-dark' },
    },
  });
}
