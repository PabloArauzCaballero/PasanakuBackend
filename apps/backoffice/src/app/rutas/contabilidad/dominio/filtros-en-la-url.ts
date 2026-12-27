import { inject, type Signal } from '@angular/core'
import { toSignal } from '@angular/core/rxjs-interop'
import { ActivatedRoute, Router } from '@angular/router'
import { map } from 'rxjs'
import type { Filtros } from './cu192-libro'

const DIA = /^\d{4}-\d{2}-\d{2}$/

/** Un día que existe: `2026-02-31` pegado a mano se descarta, no se manda. */
export function esDia(texto: string): boolean {
  if (!DIA.test(texto)) return false
  const fecha = new Date(`${texto}T00:00:00Z`)
  return !Number.isNaN(fecha.getTime()) && fecha.toISOString().startsWith(texto)
}

/** Qué valores admite cada filtro. Lo que llega en la dirección y no pasa se ignora, como si no estuviera. */
export type Admite = Readonly<Record<string, (valor: string) => boolean>>

/**
 * Los filtros de una pantalla viven en la dirección: pegar el enlace en un expediente reproduce el mismo listado, y «Atrás»
 * vuelve al filtro anterior. Solo fechas y códigos: nada de una persona.
 */
export function filtrosEnLaUrl(admite: Admite): { vigentes: Signal<Filtros>; aplicar: (nuevos: Filtros) => void } {
  const ruta = inject(ActivatedRoute)
  const router = inject(Router)
  const leer = (parametro: (n: string) => string | null): Filtros =>
    Object.fromEntries(
      Object.entries(admite).flatMap(([nombre, vale]) => {
        const valor = parametro(nombre)?.trim() ?? ''
        return valor !== '' && vale(valor) ? [[nombre, valor]] : []
      }),
    )
  const vigentes = toSignal(ruta.queryParamMap.pipe(map((p) => leer((n) => p.get(n)))), {
    initialValue: leer((n) => ruta.snapshot.queryParamMap.get(n)),
    equal: (a, b) => JSON.stringify(a) === JSON.stringify(b),
  })
  return {
    vigentes,
    aplicar: (nuevos) => {
      const queryParams = Object.fromEntries(Object.keys(admite).map((n) => [n, nuevos[n] || null]))
      void router.navigate([], { relativeTo: ruta, queryParams, queryParamsHandling: 'merge' })
    },
  }
}
