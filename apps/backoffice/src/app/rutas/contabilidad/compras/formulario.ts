import { computed, signal } from '@angular/core'
import type { Observable } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { errorEnSuCampo, type Errores } from '../dominio/cu102-altas'

/**
 * Lo común de las tres altas de Compras: qué falta en cada campo recién al intentar enviar, el rechazo del servidor junto
 * a su campo, un solo envío a la vez, y lo escrito intacto si falla.
 */
export function crearFormulario(faltantes: () => Errores) {
  const intentado = signal(false)
  const enviando = signal(false)
  const delServidor = signal<Errores>({})
  const errorDeEnvio = signal<ErrorTraducido | null>(null)
  return {
    enviando: enviando.asReadonly(),
    errorDeEnvio: errorDeEnvio.asReadonly(),
    errores: computed<Errores>(() => ({ ...delServidor(), ...(intentado() ? faltantes() : {}) })),
    /** Al corregir un campo, el rechazo que tenía deja de valer. */
    corregido: (campo: string): void => delServidor.update((e) => ({ ...e, [campo]: undefined })),
    enviar<S>(pedido: () => Observable<S>, listo: (salida: S) => void): void {
      intentado.set(true)
      if (enviando() || Object.keys(faltantes()).length > 0) return
      enviando.set(true)
      errorDeEnvio.set(null)
      delServidor.set({})
      pedido().subscribe({
        next: (salida) => {
          enviando.set(false)
          listo(salida)
        },
        error: (e: ErrorTraducido) => {
          enviando.set(false)
          const { campos, general } = errorEnSuCampo(e)
          delServidor.set(campos)
          errorDeEnvio.set(general)
        },
      })
    },
  }
}
