import { HttpClient } from '@angular/common/http'
import { inject, signal } from '@angular/core'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoConClave } from '../dominio/contrato-erp'

/** Un envío con efecto: con su clave de idempotencia, uno a la vez y con el rechazo del servidor a la vista. */
export function crearEnvio() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const enviando = signal(false)
  const fallo = signal<string | null>(null)
  return {
    enviando: enviando.asReadonly(),
    fallo: fallo.asReadonly(),
    rechazar: (mensaje: string): void => fallo.set(mensaje),
    enviar(ruta: string, cuerpo: object, listo: () => void): void {
      if (enviando()) return
      enviando.set(true)
      fallo.set(null)
      http.post(`${gateway}${ruta}`, cuerpo, { context: contextoConClave() }).subscribe({
        next: () => {
          enviando.set(false)
          listo()
        },
        error: (e: ErrorTraducido) => {
          enviando.set(false)
          fallo.set(e.mensaje)
        },
      })
    },
  }
}
