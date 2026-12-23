import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';

@Component({
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1>{{ section['label'] }}</h1>
    <p>{{ section['description'] }}</p>
    <aside>Portal preview · This workspace is not connected yet.</aside>
  `,
})
export class Section {
  protected readonly section = inject(ActivatedRoute).snapshot.data;
}
