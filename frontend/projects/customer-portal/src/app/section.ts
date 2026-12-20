import { Directory } from '@nb/ui/directory';
import { sections } from './app.routes';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';

@Component({
  imports: [Directory],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1>{{ section['label'] }}</h1>
    <p>{{ section['description'] }}</p>
    <aside>Portal preview · This workspace is not connected yet.</aside>
    @if (section['path'] === landing) {
      @defer (on immediate) {
        <nb-directory />
      }
    }
  `,
})
export class Section {
  protected readonly landing = sections[0].path;
  protected readonly section = inject(ActivatedRoute).snapshot.data;
}
