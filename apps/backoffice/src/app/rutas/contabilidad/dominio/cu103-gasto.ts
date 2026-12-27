import { httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import { GATEWAY } from '../../../nucleo/gateway'

/** `OpcionesDeGasto` de `erp.yaml`. `cuentasDisponibles` es falso si el libro no contestó: no es lo mismo que no haber. */
export type OpcionDeGasto = { id: string; codigo: string; nombre: string }
export type OpcionesDeGasto = { centros: OpcionDeGasto[]; cuentas: OpcionDeGasto[]; cuentasDisponibles: boolean }

export function opcionesDeGasto() {
  const gateway = inject(GATEWAY)
  return httpResource<OpcionesDeGasto>(() => `${gateway}/erp/opciones-de-gasto`)
}
