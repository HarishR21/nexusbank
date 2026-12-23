import { inject } from '@angular/core';
import { Theme } from '@nb/core';
import { AppearancePicker } from '@nb/ui';
import { ChangeDetectionStrategy, Component, ElementRef, viewChild, signal } from '@angular/core';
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
  private readonly content = viewChild.required<ElementRef<HTMLElement>>('content');
  protected readonly expanded = signal(true);
  protected readonly current = signal('');

  protected onActivate(outlet: RouterOutlet) {
    this.current.set(outlet.activatedRouteData['label']);
    this.content().nativeElement.focus();
  }
}
