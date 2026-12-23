import { Routes } from '@angular/router';

export const sections = [
  {
    path: 'dashboard',
    label: 'Dashboard',
    description: 'Review branch activity and assigned work.',
  },
  {
    path: 'approvals',
    label: 'Approvals',
    description: 'Inspect requests awaiting an independent decision.',
  },
  {
    path: 'customers',
    label: 'Customers',
    description: 'Review applications and customer records.',
  },
  { path: 'teller', label: 'Teller', description: 'Manage cash sessions and receipts.' },
  { path: 'reports', label: 'Reports', description: 'Explore operational reports and statements.' },
];

export const routes: Routes = [
  ...sections.map((section) => ({
    path: section.path,
    data: section,
    title: section.label + ' | NexusBank Employee',
    loadComponent: () => import('./section').then((module) => module.Section),
  })),
  { path: '**', redirectTo: sections[0].path },
];
