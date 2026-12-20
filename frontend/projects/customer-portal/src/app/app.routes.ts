import { Routes } from '@angular/router';

export const sections = [
  { path: 'home', label: 'Home', description: 'Review balances, activity and pending requests.' },
  {
    path: 'accounts',
    label: 'Accounts',
    description: 'Explore accounts, statements and receipts.',
  },
  { path: 'pay', label: 'Pay', description: 'Manage beneficiaries and send money.' },
  { path: 'support', label: 'Support', description: 'Track requests and raise disputes.' },
  { path: 'more', label: 'More', description: 'Manage your profile, notifications and security.' },
];

export const routes: Routes = [
  {
    path: 'pay',
    title: 'Pay | NexusBank Customer',
    loadChildren: () => import('./pay/pay').then((m) => m.payRoutes),
  },
  ...sections
    .filter((section) => section.path !== 'pay')
    .map((section) => ({
      path: section.path,
      data: section,
      title: section.label + ' | NexusBank Customer',
      loadComponent: () => import('./section').then((module) => module.Section),
    })),
  { path: '**', redirectTo: sections[0].path },
];
