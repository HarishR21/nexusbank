import { providePortalHttp } from '@nb/core';
import { provideControls } from '@nb/ui';
import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter } from '@angular/router';
import { routes } from './app.routes';

export const appConfig: ApplicationConfig = {
  providers: [
    providePortalHttp(),
    provideControls(),
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
  ],
};
