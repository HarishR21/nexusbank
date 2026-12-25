import { Component, computed, inject, input, output, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  LucideLandmark,
  LucideUsers,
  LucideLayoutDashboard,
  LucideShieldCheck,
  LucideClipboardCheck,
  LucideArrowUpRight,
  LucideMenu,
  LucideLogOut,
  LucideCreditCard,
} from '@lucide/angular';
import { Theme } from './theme';
import { SessionControls } from './security';

export const tools = {
  branches: ['Branches', 'Find locations, review assignments and manage branch status.'],
  staff: ['Staff', 'View employees, appointments and transfer requests.'],
  approvals: ['Approvals', 'Review pending work and follow submitted requests.'],
  verify: ['Payment verification', 'Confirm a pending transfer or beneficiary with an email code.'],
  security: ['Security settings', 'Review active sessions and recent sign-ins.'],
} as const;
export type Tool = keyof typeof tools;

@Component({
  selector: 'nb-workspace',
  imports: [
    RouterLink,
    SessionControls,
    LucideLandmark,
    LucideUsers,
    LucideLayoutDashboard,
    LucideShieldCheck,
    LucideClipboardCheck,
    LucideArrowUpRight,
    LucideMenu,
    LucideLogOut,
    LucideCreditCard,
  ],
  templateUrl: './workspace.html',
})
export class Workspace {
  readonly employee = input(false);
  readonly title = input.required<string>();
  readonly identity = input.required<string>();
  readonly description = input.required<string>();
  readonly links = input.required<Tool[]>();
  readonly logout = output<void>();
  readonly theme = inject(Theme);
  readonly tools = tools;
  readonly collapsed = signal(false);
  private readonly router = inject(Router);
  private readonly path = signal(this.router.url.slice(1));
  readonly active = computed(() => this.links().find((key) => key === this.path()));
  constructor() {
    this.router.events.pipe(takeUntilDestroyed()).subscribe((event) => {
      if (event instanceof NavigationEnd) {
        this.path.set(event.urlAfterRedirects.slice(1));
        document.getElementById('workspace')?.focus();
      }
    });
  }
}
