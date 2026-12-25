import { inject, Injectable, signal } from '@angular/core'
import { ClaveDeOperacion } from '../../../nucleo/clave-de-operacion'
import { Sesion } from '../../../nucleo/sesion'

type Duda = { clave: string; monto: string }
const DONDE = 'aportaya.retiros-en-duda'

/**
 * Los retiros que no sabemos si se hicieron, por persona y negocio. Quedan escritos en la pestaña ANTES de enviarse y hasta
 * saber cómo terminaron: ni salir de «Retirar», ni recargar, ni volver a ingresar pueden empezar otro retiro con otra clave.
 * Solo la clave y el monto; nunca el código, la evidencia ni la cuenta. No es un secreto: sin la sesión no sirve (95.6.2).
 */
@Injectable({ providedIn: 'root' })
export class RetirosEnDuda {
  private readonly sesion = inject(Sesion)
  private readonly claves = new ClaveDeOperacion()
  private readonly dudas = signal<Readonly<Record<string, Duda>>>(leer())

  /** La del retiro en duda de ese negocio, si hay uno; si no, la del próximo. */
  clave(socioId: string): string {
    return this.dudas()[this.de(socioId)]?.clave ?? this.claves.valor(this.de(socioId))
  }

  /** El monto del retiro sin confirmar de ese negocio; nulo si no hay ninguno. */
  monto(socioId: string): string | null {
    return this.dudas()[this.de(socioId)]?.monto ?? null
  }

  anotar(socioId: string, monto: string): void {
    this.guardar({ ...this.dudas(), [this.de(socioId)]: { clave: this.clave(socioId), monto } })
  }

  /** Ese envío no llegó a pedir nada: no hay duda, y la clave sigue siendo la misma. */
  olvidar(socioId: string): void {
    this.guardar(Object.fromEntries(Object.entries(this.dudas()).filter(([id]) => id !== this.de(socioId))))
  }

  /** Se supo cómo terminó: el próximo retiro es otra operación. */
  resolver(socioId: string): void {
    this.olvidar(socioId)
    this.claves.valor(this.de(socioId))
    this.claves.cerrar()
  }

  private de(socioId: string): string {
    return `${this.sesion.quien() ?? ''} ${socioId}`
  }

  private guardar(dudas: Record<string, Duda>): void {
    this.dudas.set(dudas)
    try {
      if (Object.keys(dudas).length) sessionStorage.setItem(DONDE, JSON.stringify(dudas))
      else sessionStorage.removeItem(DONDE)
    } catch {
      // Sin almacenamiento (modo privado estricto): queda en memoria, y el servidor frena un retiro igual.
    }
  }
}

function leer(): Record<string, Duda> {
  try {
    const leido: unknown = JSON.parse(sessionStorage.getItem(DONDE) ?? '{}')
    if (typeof leido !== 'object' || leido === null) return {}
    return Object.fromEntries(Object.entries(leido).filter(([, d]) => typeof d?.clave === 'string' && /^\d+\.\d{2}$/.test(d?.monto)))
  } catch {
    return {}
  }
}
