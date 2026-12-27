import { HttpBackend, HttpClient } from '@angular/common/http'
import { InjectionToken, inject } from '@angular/core'
import { type NavigationError, withNavigationErrorHandler } from '@angular/router'
import { esCodigoQueYaNoEsta, recargarPorVersionNueva } from '@aportaya/dominio-cliente/version-nueva'
import { Avisos } from '@aportaya/ui/toast/toast'
import { catchError, map, of, timeout, type Observable } from 'rxjs'

/** ¿El servidor de esta página contesta? `index.html` nunca se guarda sin preguntar, así que sin conexión falla. */
export const SERVIDOR_RESPONDE = new InjectionToken<() => Observable<boolean>>('aportaya.servidorResponde', {
  providedIn: 'root',
  factory: () => {
    const http = new HttpClient(inject(HttpBackend))
    return () => http.head('/index.html', { responseType: 'text' }).pipe(timeout(5000), map(() => true), catchError(() => of(false)))
  },
})

/** Adónde se va recargando. Aparte, para probarlo sin que la prueba navegue. */
export const IR_RECARGANDO = new InjectionToken<(url: string) => void>('aportaya.irRecargando', {
  providedIn: 'root',
  factory: () => (url) => location.assign(url),
})

export const SIN_CONEXION = 'No pudimos abrir esta sección porque no hay conexión.'
export const NO_ABRE = 'No pudimos abrir esta sección. Probá de nuevo en un minuto.'

/**
 * Bajar el código de una sección falla igual por dos causas: un despliegue que ya no lo tiene, o que no hay conexión. Lo
 * primero se arregla recargando; lo segundo, recargar lo empeora: deja a la persona en la página de error del navegador,
 * sin lo que estaba viendo. Por eso antes se pregunta si el servidor contesta.
 */
export function alFallarLaNavegacion(e: NavigationError): void {
  if (typeof window === 'undefined' || !esCodigoQueYaNoEsta(e.error)) return
  const [responde, ir, avisos] = [inject(SERVIDOR_RESPONDE), inject(IR_RECARGANDO), inject(Avisos)]
  const avisar = (texto: string) => {
    if (avisos.actual()?.texto !== texto) avisos.mostrar(texto, 'error', { texto: 'Reintentar', alPulsar: intentar })
  }
  const intentar = () =>
    void responde().subscribe((si) => {
      if (!si) avisar(SIN_CONEXION)
      else if (!recargarPorVersionNueva(e.url, almacen(), Date.now(), ir)) avisar(NO_ABRE)
    })
  intentar()
}

/** Leer `sessionStorage` puede lanzar por sí solo cuando el navegador bloquea el almacenamiento. */
function almacen(): Storage | undefined {
  try {
    return window.sessionStorage
  } catch {
    return undefined
  }
}

export const conRecargaPorVersionNueva = () => withNavigationErrorHandler((e) => alFallarLaNavegacion(e))
