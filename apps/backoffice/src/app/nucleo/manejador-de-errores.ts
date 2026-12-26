import { HttpBackend, HttpClient } from '@angular/common/http'
import { ErrorHandler, Injectable, InjectionToken, inject, type Provider } from '@angular/core'
import { describir, plataformaDe, RegistroDeErrores, versionDe, type ErrorParaRegistrar } from '@aportaya/dominio-cliente/registro-de-errores'
import { GATEWAY } from './gateway'

/** Cómo sale el error hacia el servidor. Aparte, para poder probar el manejador sin red. */
export const ENVIO_DE_ERRORES = new InjectionToken<(e: ErrorParaRegistrar) => void>('aportaya.envioDeErrores', {
  providedIn: 'root',
  factory: () => {
    // `HttpBackend` y no el cliente de siempre: sin interceptores no viaja la sesión de la persona y un fallo acá no
    // vuelve a entrar como un error nuevo.
    const http = new HttpClient(inject(HttpBackend))
    const gateway = inject(GATEWAY)
    return (e) => {
      if (gateway) http.post(`${gateway}/plataforma/errores-de-cliente`, e).subscribe({ error: () => undefined })
    }
  },
})

/**
 * CU-189 · Lo que ninguna pantalla atrapó. Sigue apareciendo en la consola como siempre, y además se registra sin su
 * mensaje (ver `registro-de-errores.ts` de dominio-cliente). Registrar nunca puede romper la pantalla.
 */
@Injectable()
export class ManejadorDeErrores extends ErrorHandler {
  private readonly enviar = inject(ENVIO_DE_ERRORES)
  /** Al azar en cada carga: sirve para contar sesiones, no para reconocer a una persona. */
  private readonly sesionId = typeof crypto === 'undefined' || !crypto.randomUUID ? undefined : crypto.randomUUID()
  private readonly registro = new RegistroDeErrores({ enviar: (e) => this.enviar(e), luego: (hacer, ms) => void setTimeout(hacer, ms) })

  override handleError(error: unknown): void {
    super.handleError(error)
    const sesionId = this.sesionId
    if (typeof window === 'undefined' || !sesionId) return
    this.registro.anotar(() =>
      describir(error, location.pathname, {
        superficie: 'BACKOFFICE',
        version: versionDe([...document.scripts].map((s) => s.src)),
        plataforma: plataformaDe(navigator.userAgent),
        sesionId,
      }),
    )
  }
}

export const proveerManejadorDeErrores = (): Provider => ({ provide: ErrorHandler, useClass: ManejadorDeErrores })
