import { signal } from '@angular/core'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { textosCuentaDestino } from '../textos'
import { crearMirarCuenta, rechazoDeCuenta, type CuentaPorVerificar } from './verificacion-de-cuenta'

/** The account the operator looked at: only what was seen can be decided. Build it in an injection context (a component field). */
export class CuentaMirada {
  readonly cargando = signal(false)
  readonly error = signal('')
  private readonly vista = signal<CuentaPorVerificar | null>(null)
  private readonly consultar = crearMirarCuenta()

  /** What was seen of THAT account; `null` if the identifier changed since. */
  de(cuentaId: string): CuentaPorVerificar | null {
    const v = this.vista()
    return v && v.cuentaId.toLowerCase() === cuentaId.trim().toLowerCase() ? v : null
  }

  mirar(cuentaId: string): void {
    if (this.cargando()) return
    this.olvidar()
    this.cargando.set(true)
    this.consultar(cuentaId).subscribe({
      next: (v) => {
        this.cargando.set(false)
        this.vista.set(v)
      },
      error: (x: unknown) => {
        this.cargando.set(false)
        const e = x as ErrorTraducido
        const sinRespuesta = e.sinConexion || e.tiempoAgotado || (e.estado ?? 0) === 0 || (e.estado ?? 0) >= 500
        this.error.set(sinRespuesta ? textosCuentaDestino.errores.noSePudoVer : rechazoDeCuenta(e).mensaje)
      },
    })
  }

  olvidar(): void {
    this.vista.set(null)
    this.error.set('')
  }
}
