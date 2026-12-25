import { httpResource } from '@angular/common/http'
import { computed, inject, Injectable, linkedSignal, type Signal } from '@angular/core'
import type { BilleteraDeSocio } from 'clientes/angular/nucleo-financiero'
import type { ListaDeMisSocios } from 'clientes/angular/publicidad'
import { GATEWAY } from './gateway'
import type { Plano } from './plano'
import { abre, type Permiso, type Rol, type Vista } from './roles'
import { Sesion } from './sesion'

export type MiSocio = Plano<ListaDeMisSocios>['items'][number]

/**
 * El socio con el que se está trabajando y el rol de la persona en ESE socio (`listarMisSocios`, CU-145). Quien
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
  readonly rol = computed(() => this.socio()?.rol ?? null)

  /**
   * Solo para decidir si el menú ofrece «Retirar» (CU-149: oculto con `retirosHabilitados = false`). La pide quien
   * puede retirar; el servidor la vuelve a exigir al retirar (409 AP-CU149-01).
   */
  readonly billetera = httpResource<Plano<BilleteraDeSocio>>(() => {
    const id = this.elegidoId()
    return id && abre('retirar', this.socio()) ? `${this.gateway}/billeteras-de-socio/${encodeURIComponent(id)}` : undefined
  })
  readonly retirosHabilitados = computed(() => this.billetera.hasValue() && this.billetera.value().retirosHabilitados)

  elegir(socioId: string): void {
    this.elegidoId.set(socioId)
  }

  puede(vista: Vista): boolean {
    if (!abre(vista, this.socio())) return false
    return vista !== 'retirar' || this.retirosHabilitados()
  }
}

/**
 * Si la persona puede hacer esa acción en el negocio elegido (E7, CU-145), para no ofrecerle un botón que el servidor
 * rechaza. Mientras el servidor no informe `permisos`, decide lo que decía el rol.
 */
export function crearPermiso(permiso: Permiso, segunElRol: (rol: Rol | null) => boolean = () => true): Signal<boolean> {
  const activo = inject(SocioActivo)
  return computed(() => activo.socio()?.permisos?.includes(permiso) ?? segunElRol(activo.rol()))
}
