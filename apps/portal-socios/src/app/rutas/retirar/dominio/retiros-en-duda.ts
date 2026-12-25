import { effect, inject, Injectable, signal } from '@angular/core'
import { ClaveDeOperacion } from '../../../nucleo/clave-de-operacion'
import { Sesion } from '../../../nucleo/sesion'

/**
 * Los retiros que no sabemos si se hicieron, por negocio. Vive fuera de la pantalla: salir de «Retirar» y volver no puede
 * empezar otro retiro con otra clave. Solo en memoria, y se vacía al cerrar la sesión: la clave es de quien la usó.
 */
@Injectable({ providedIn: 'root' })
export class RetirosEnDuda {
  private readonly sesion = inject(Sesion)
  private claves = new ClaveDeOperacion()
  private readonly montos = signal<Readonly<Record<string, string>>>({})

  constructor() {
    let abierta = false
    effect(() => {
      const ahora = this.sesion.abierta()
      if (abierta && !ahora) {
        this.claves = new ClaveDeOperacion()
        this.montos.set({})
      }
      abierta = ahora
    })
  }

  clave(socioId: string): string {
    return this.claves.valor(socioId)
  }

  /** El monto del retiro sin confirmar de ese negocio; nulo si no hay ninguno. */
  monto(socioId: string): string | null {
    return this.montos()[socioId] ?? null
  }

  anotar(socioId: string, monto: string): void {
    this.montos.update((m) => ({ ...m, [socioId]: monto }))
  }

  /** Se supo cómo terminó: el próximo retiro es otra operación. */
  resolver(socioId: string): void {
    this.claves.valor(socioId)
    this.claves.cerrar()
    this.montos.update((m) => Object.fromEntries(Object.entries(m).filter(([id]) => id !== socioId)))
  }
}
