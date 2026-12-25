import { bootstrapApplication } from '@angular/platform-browser';
import { provideAccessRoutes, providePortalHttp } from '@nb/core';
import { appConfig } from './app/app.config';
import { App } from './app/app';

async function start() {
  if (location.pathname === '/access') {
    const { Access } = await import('./app/access');
    return bootstrapApplication(Access, { providers: [providePortalHttp(), provideAccessRoutes()] });
  }
  return bootstrapApplication(App, appConfig);
}

start().catch(() => console.error('Customer portal could not start.'));
