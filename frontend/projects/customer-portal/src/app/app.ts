import { inject } from '@angular/core';
import { Theme } from '@nb/core';
import { AppearancePicker } from '@nb/ui';
import { ChangeDetectionStrategy, Component, ElementRef, viewChild } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { sections } from './app.routes';

@Component({
  imports: [AppearancePicker, RouterOutlet, RouterLink, RouterLinkActive],
  selector: 'app-root',
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class App {
  protected readonly theme = inject(Theme);
  protected readonly sections = sections;
  protected readonly icons: Record<string, string> = {
    home: 'M3 10L12 3L21 10V21H15V14H9V21H3Z',
    accounts: 'M2 9L12 3L22 9ZM6 12V18M12 12V18M18 12V18M3 21H21',
    pay: 'M3 8H21L16 3M21 16H3L8 21',
    support: 'M3 16V12A9 9 0 0 1 21 12V17Q21 21 13 21M3 12H7V17H3ZM21 12H17V17H21Z',
    more: 'M4 12H5M11 12H12M18 12H19',
  };
  private readonly content = viewChild.required<ElementRef<HTMLElement>>('content');

  protected onActivate() {
    this.content().nativeElement.focus();
  }
}
