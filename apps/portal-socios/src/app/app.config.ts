import { ApplicationConfig, provideAppInitializer, provideBrowserGlobalErrorListeners, provideZonelessChangeDetection } from '@angular/core'
import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { provideRouter, withComponentInputBinding } from '@angular/router'
import { routes } from './app.routes'
import { inicializarSesion } from './nucleo/arranque'
import { GATEWAY, gatewayPorDefecto } from './nucleo/gateway'
import { INTERCEPTORES } from './nucleo/interceptores'

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideZonelessChangeDetection(),
    provideRouter(routes, withComponentInputBinding()),
    // Ningún componente inyecta HttpClient: la red pasa por estos interceptores y por los `dominio/` de cada vista.
    provideHttpClient(withInterceptors(INTERCEPTORES)),
    { provide: GATEWAY, useValue: gatewayPorDefecto() },
    // Antes de montar cualquier ruta: intenta restaurar la sesión con la cookie de refresco.
    provideAppInitializer(inicializarSesion()),
  ],
}
