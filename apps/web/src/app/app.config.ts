import { ApplicationConfig, provideBrowserGlobalErrorListeners, provideZonelessChangeDetection } from '@angular/core'
import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http'
import { provideRouter, UrlSerializer, withComponentInputBinding } from '@angular/router'
import { provideClientHydration, withEventReplay, withIncrementalHydration } from '@angular/platform-browser'
import { routes } from './app.routes'
import { erroresInterceptor } from './nucleo/errores.interceptor'
import { timeoutInterceptor } from './nucleo/timeout.interceptor'
import { trazaInterceptor } from './nucleo/traza.interceptor'
import { GATEWAY, gatewayPorDefecto } from './nucleo/gateway'
import { DireccionesRotas } from './nucleo/direcciones-rotas'
import { proveerManejadorDeErrores } from './nucleo/manejador-de-errores'
import { conRecargaPorVersionNueva } from './nucleo/version-nueva'
import { proveerTutorialesDelSitio } from './tutoriales/proveer'

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    // CU-189: lo que ninguna pantalla atrapó se registra, sin el mensaje del error.
    proveerManejadorDeErrores(),
    provideZonelessChangeDetection(),
    provideRouter(routes, withComponentInputBinding(), conRecargaPorVersionNueva()),
    { provide: UrlSerializer, useClass: DireccionesRotas },
    // Hidratación incremental: los verificadores se hidratan cuando se ven; el contenido no.
    provideClientHydration(withEventReplay(), withIncrementalHydration()),
    provideHttpClient(withFetch(), withInterceptors([trazaInterceptor, erroresInterceptor, timeoutInterceptor])),
    { provide: GATEWAY, useValue: gatewayPorDefecto() },
    // La guía interactiva: catálogo perezoso, avance por navegador y visitante anónimo.
    ...proveerTutorialesDelSitio(),
  ],
}
