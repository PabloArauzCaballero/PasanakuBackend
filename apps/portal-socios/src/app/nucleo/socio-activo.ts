import { httpResource } from '@angular/common/http'
import { computed, inject, Injectable, linkedSignal } from '@angular/core'
import type { BilleteraDeSocio } from 'clientes/angular/nucleo-financiero'
import type { ListaDeMisSocios } from 'clientes/angular/publicidad'
import { GATEWAY } from './gateway'
import type { Plano } from './plano'
import { permite, type Permiso, type Vista } from './roles'
import { Sesion } from './sesion'

export type MiSocio = Plano<ListaDeMisSocios>['items'][number]

/**
 * El socio con el que se está trabajando y lo que la persona puede en ESE socio (`listarMisSocios`, CU-145). Quien
 * representa a más de uno elige en el selector de la cabecera; con uno solo, queda elegido. El identificador vive en
 * memoria: no es secreto, pero tampoco hace falta guardarlo.
 */
@Injectable({ providedIn: 'root' })
export class SocioActivo {
  private readonly gateway = inject(GATEWAY)
  private readonly sesion = inject(Sesion)

  readonly mios = httpResource<Plano<ListaDeMisSocios>>(() => (this.sesion.abierta() ? `${this.gateway}/socios/mios` : undefined))
  readonly lista = computed<MiSocio[]>(() => (this.mios.hasValue() ? this.mios.value().items : []))

  /** Se reinicia al cambiar la lista: el primero si es el único, el que estaba si sigue estando. */
  readonly elegidoId = linkedSignal<MiSocio[], string | null>({
    source: this.lista,
    computation: (lista, previo) => {
      if (previo?.value && lista.some((s) => s.socioId === previo.value)) return previo.value
      return lista.length === 1 ? lista[0]!.socioId : null
    },
  })
  readonly socio = computed(() => this.lista().find((s) => s.socioId === this.elegidoId()) ?? null)
  /** Lo que la persona puede en ESTE negocio. Sin la lista del servidor no puede nada: falla cerrado. */
  readonly permisos = computed<ReadonlySet<Permiso>>(() => {
    const suyos = new Set<Permiso>(this.socio()?.permisos ?? [])
    // La analítica son los números de todo el negocio: no se abre a quien trabaja en algunas sucursales (AP-CU150-02).
    if (!this.todasLasSucursales()) suyos.delete('ANALITICA_VER')
    return suyos
  })
  readonly plantilla = computed(() => this.socio()?.plantilla ?? this.socio()?.rol ?? null)
  readonly todasLasSucursales = computed(() => this.socio()?.todasLasSucursales ?? false)

  /**
   * Solo para decidir si el menú ofrece «Retirar» (CU-149: oculto con `retirosHabilitados = false`). La pide quien
   * puede retirar; el servidor la vuelve a exigir al retirar (409 AP-CU149-01).
   */
  readonly billetera = httpResource<Plano<BilleteraDeSocio>>(() => {
    const id = this.elegidoId()
    return id && permite('retirar', this.permisos()) ? `${this.gateway}/billeteras-de-socio/${encodeURIComponent(id)}` : undefined
  })
  readonly retirosHabilitados = computed(() => this.billetera.hasValue() && this.billetera.value().retirosHabilitados)

  elegir(socioId: string): void {
    this.elegidoId.set(socioId)
  }

  tiene(permiso: Permiso): boolean {
    return this.permisos().has(permiso)
  }

  puede(vista: Vista): boolean {
    if (!permite(vista, this.permisos())) return false
    return vista !== 'retirar' || this.retirosHabilitados()
  }
}
