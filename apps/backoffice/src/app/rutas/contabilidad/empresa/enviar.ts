import { signal } from '@angular/core'
import type { Observable } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'

/** Un envío con efecto: uno a la vez y con el rechazo del servidor a la vista. */
export function crearEnvio() {
  const enviando = signal(false)
  const fallo = signal<string | null>(null)
  return {
    enviando: enviando.asReadonly(),
    fallo: fallo.asReadonly(),
    rechazar: (mensaje: string): void => fallo.set(mensaje),
    enviar<T>(envio: Observable<T>, listo: (salida: T) => void): void {
      if (enviando()) return
      enviando.set(true)
      fallo.set(null)
      envio.subscribe({
        next: (salida) => {
          enviando.set(false)
          listo(salida)
        },
        error: (e: ErrorTraducido) => {
          enviando.set(false)
          fallo.set(e.mensaje)
        },
      })
    },
  }
}
