import { signal } from '@angular/core'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { textosCuentaDestino } from '../textos'
import { crearMirarCuenta, rechazoDeCuenta, type CuentaPorVerificar } from './verificacion-de-cuenta'

/** The account the operator looked at: only what was seen can be decided. Build it in an injection context (a component field). */
export class CuentaMirada {
  readonly cargando = signal(false)
  private readonly error = signal<{ cuentaId: string; mensaje: string } | null>(null)
  private readonly vista = signal<CuentaPorVerificar | null>(null)
  private readonly consultar = crearMirarCuenta()

  /** What was seen of THAT account; `null` if the identifier changed since. */
  de(cuentaId: string): CuentaPorVerificar | null {
    const v = this.vista()
    return v && v.cuentaId.toLowerCase() === cuentaId.trim().toLowerCase() ? v : null
  }

  /** Why THAT account could not be seen; empty if the identifier changed since. */
  errorDe(cuentaId: string): string {
    const e = this.error()
    return e && e.cuentaId === cuentaId.trim().toLowerCase() ? e.mensaje : ''
  }

  /** `alTerminar` runs once there is something to read: the data or the reason. */
  mirar(cuentaId: string, alTerminar?: () => void): void {
    if (this.cargando()) return
    this.olvidar()
    this.cargando.set(true)
    this.consultar(cuentaId).subscribe({
      next: (v) => {
        this.cargando.set(false)
        this.vista.set(v)
        alTerminar?.()
      },
      error: (x: unknown) => {
        this.cargando.set(false)
        const e = x as ErrorTraducido
        const sinRespuesta = e.sinConexion || e.tiempoAgotado || (e.estado ?? 0) === 0 || (e.estado ?? 0) >= 500
        this.error.set({ cuentaId: cuentaId.trim().toLowerCase(), mensaje: sinRespuesta ? textosCuentaDestino.errores.noSePudoVer : rechazoDeCuenta(e).mensaje })
        alTerminar?.()
      },
    })
  }

  olvidar(): void {
    this.vista.set(null)
    this.error.set(null)
  }
}
