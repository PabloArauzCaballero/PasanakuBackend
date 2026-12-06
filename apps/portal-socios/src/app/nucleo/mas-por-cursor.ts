import { HttpClient, type HttpResourceRef } from '@angular/common/http'
import { computed, inject, linkedSignal, signal } from '@angular/core'
import type { ErrorTraducido } from './errores'

type Pagina<T> = { items: T[]; proximoCursor?: string | null }

/**
 * Las páginas que siguen a la primera de un listado por cursor (`?cursor=<proximoCursor>`, regla 96.6): nada se corta
 * en silencio en el ítem 50 (R0-637 H2). La primera la sigue pidiendo la vista con su `httpResource`; esto agrega las
 * siguientes con su propio «cargando» y su propio error, sin tocar las ya cargadas. Si la primera cambia (otro filtro u
 * otro socio), lo agregado se descarta y una respuesta tardía de la consulta anterior se ignora.
 */
export function crearMasPorCursor<T>(primera: HttpResourceRef<Pagina<T> | undefined>, url: (cursor: string) => string | undefined) {
  const http = inject(HttpClient)
  const base = computed(() => (primera.hasValue() ? primera.value() : undefined))
  const extra = linkedSignal<Pagina<T> | undefined, { items: T[]; cursor: string | null }>({
    source: base,
    computation: (p) => ({ items: [], cursor: p?.proximoCursor ?? null }),
  })
  const cargando = signal(false)
  const error = signal<string | null>(null)
  return {
    items: computed<T[]>(() => [...(base()?.items ?? []), ...extra().items]),
    hayMas: computed(() => !!extra().cursor),
    cargando: cargando.asReadonly(),
    error: error.asReadonly(),
    cargar(): void {
      const cursor = extra().cursor
      const destino = cursor ? url(cursor) : undefined
      if (!destino || cargando()) return
      const fuente = base()
      cargando.set(true)
      error.set(null)
      http.get<Pagina<T>>(destino).subscribe({
        next: (p) => {
          cargando.set(false)
          if (base() !== fuente) return
          extra.update((e) => ({ items: [...e.items, ...p.items], cursor: p.proximoCursor ?? null }))
        },
        error: (e: ErrorTraducido) => {
          cargando.set(false)
          if (base() === fuente) error.set(e.mensaje)
        },
      })
    },
  }
}

export type MasPorCursor<T> = ReturnType<typeof crearMasPorCursor<T>>
