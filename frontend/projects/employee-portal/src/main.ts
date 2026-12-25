import { bootstrapApplication } from '@angular/platform-browser';
import { appConfig } from './app/app.config';
import { App } from './app/app';
import { provideAccessRoutes, providePortalHttp } from '@nb/core';

async function start() {
  if (location.pathname === '/access') {
    const { Access } = await import('./app/access');
    return bootstrapApplication(Access, { providers: [providePortalHttp(), provideAccessRoutes()] });
  }
  return bootstrapApplication(App, appConfig);
}

start().catch(() => console.error('Employee portal could not start.'));
