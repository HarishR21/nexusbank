import { bootstrapApplication } from '@angular/platform-browser';
import { provideAccessRoutes, providePortalHttp } from '@nb/core';

async function start() {
  if (location.pathname === '/access') {
    const { Access } = await import('./app/access');
    return bootstrapApplication(Access, { providers: [providePortalHttp(), provideAccessRoutes()] });
  }
  const [{ App }, { appConfig }] = await Promise.all([
    import('./app/app'), import('./app/app.config'),
  ]);
  return bootstrapApplication(App, appConfig);
}

start().catch(() => console.error('Employee portal could not start.'));
