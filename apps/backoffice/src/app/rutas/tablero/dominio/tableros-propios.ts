import { HttpClient, httpResource } from '@angular/common/http'
import { inject, Injectable, type Signal } from '@angular/core'
import type { IndicadoresDisponibles, PaginaDeTableros, Tablero } from 'clientes/angular/auditoria'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'
import type { ErrorParaVista } from '@aportaya/ui/error-de-envio/error-de-envio'
import { traducirError } from './bandejas'
import { borradorDe, type Area, type Borrador } from '../propios/armado'

export const TABLEROS_POR_PAGINA = 20

export function recursoMisTableros(pagina: Signal<number>) {
  const gateway = inject(GATEWAY)
  return httpResource<PaginaDeTableros>(() => ({ url: `${gateway}/indicadores/tableros`, params: { pagina: pagina(), limite: TABLEROS_POR_PAGINA } }))
}

/** Sin `id`, no pide nada: es un tablero nuevo. */
export function recursoTableroPropio(id: Signal<string | undefined>) {
  const gateway = inject(GATEWAY)
  return httpResource<Tablero>(() => (id() ? `${gateway}/indicadores/tableros/${encodeURIComponent(id()!)}` : undefined))
}

export function recursoDisponibles() {
  const gateway = inject(GATEWAY)
  return httpResource<IndicadoresDisponibles>(() => `${gateway}/indicadores/disponibles`)
}

/** CU-240 y CU-241 · lo que cambia un tablero. Los errores llegan ya traducidos por el interceptor. */
@Injectable({ providedIn: 'root' })
export class TablerosPropios {
  private readonly http = inject(HttpClient)
  private readonly base = `${inject(GATEWAY)}/indicadores/tableros`

  /**
   * `intento` es de quien abrió el formulario: si la respuesta se pierde, volver a guardar no crea otro. Si entre los dos intentos se
   * cambió algo, el servidor devuelve el primero, y se guarda encima lo último.
   */
  async crear(b: Borrador, intento: string): Promise<Tablero> {
    const creado = await firstValueFrom(this.http.post<Tablero>(this.base, cuerpo(b), { context: contextoIdempotente(intento) }))
    return JSON.stringify(cuerpo(borradorDe(creado))) === JSON.stringify(cuerpo(b)) ? creado : this.cambiar(creado, b)
  }

  cambiar(t: Tablero, b: Borrador): Promise<Tablero> {
    return firstValueFrom(this.http.put<Tablero>(`${this.base}/${t.id}`, { ...cuerpo(b), version: t.version }))
  }

  copiar(t: Tablero, intento: string): Promise<Tablero> {
    return firstValueFrom(this.http.post<Tablero>(`${this.base}/${t.id}/copias`, null, { context: contextoIdempotente(intento) }))
  }

  borrar(t: Tablero): Promise<void> {
    return firstValueFrom(this.http.delete<void>(`${this.base}/${t.id}`, { params: { version: t.version } }))
  }

  compartir(t: Tablero, areas: readonly Area[]): Promise<Tablero> {
    return firstValueFrom(this.http.put<Tablero>(`${this.base}/${t.id}/areas`, { areas, version: t.version }))
  }

  tomar(t: Tablero): Promise<Tablero> {
    return firstValueFrom(this.http.put<Tablero>(`${this.base}/${t.id}/dueno`, null, { params: { version: t.version } }))
  }
}

function cuerpo(b: Borrador) {
  return { nombre: b.nombre.trim(), granularidad: b.granularidad, tarjetas: b.tarjetas.map(({ codigo, forma }) => ({ codigo, forma })) }
}

/** El interceptor ya lo tradujo y dice con qué estado respondió: con eso se sabe si pudo haberse guardado. */
export function errorParaVista(e: unknown): ErrorParaVista {
  return typeof e === 'object' && e !== null && 'mensaje' in e ? (e as ErrorParaVista) : traducirError(e)
}
