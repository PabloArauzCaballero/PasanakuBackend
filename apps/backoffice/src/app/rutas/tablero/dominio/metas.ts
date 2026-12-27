import { HttpClient, httpResource } from '@angular/common/http'
import { inject, Injectable, type Signal } from '@angular/core'
import type { AvisoDeUmbral, EntradaAvisoDeUmbral, EntradaMeta, Meta, PaginaDeAvisosDeUmbral, PaginaDeMetas } from 'clientes/angular/auditoria'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'

export const METAS_POR_PAGINA = 20

/** Las unidades en que se publican los indicadores; la meta y el umbral se comparan solo con la suya. */
export const UNIDADES = [
  { valor: 'BOB', texto: 'Bolivianos' },
  { valor: 'CONTEO', texto: 'Cantidad' },
  { valor: 'PORCENTAJE', texto: 'Porcentaje' },
  { valor: 'DIAS', texto: 'Días' },
  { valor: 'HORAS', texto: 'Horas' },
  { valor: 'VECES', texto: 'Veces' },
  { valor: 'MILISEGUNDOS', texto: 'Milisegundos' },
] as const

export const nombreDeUnidad = (u: string): string => UNIDADES.find((x) => x.valor === u)?.texto ?? u

/** El importe viaja como cadena decimal; se acepta la coma al escribirlo y nunca pasa por `number` (regla 91). */
export function importe(texto: string): string | undefined {
  const limpio = texto.trim().replace(',', '.')
  return /^-?\d{1,12}(\.\d{1,4})?$/.test(limpio) ? limpio : undefined
}

export const esPeriodo = (texto: string): boolean => /^\d{4}(-(0[1-9]|1[0-2])(-(0[1-9]|[12]\d|3[01]))?)?$/.test(texto.trim())

export function recursoMetas(pagina: Signal<number>) {
  const gateway = inject(GATEWAY)
  return httpResource<PaginaDeMetas>(() => ({ url: `${gateway}/indicadores/metas`, params: { pagina: pagina(), limite: METAS_POR_PAGINA } }))
}

export function recursoUmbrales(pagina: Signal<number>) {
  const gateway = inject(GATEWAY)
  return httpResource<PaginaDeAvisosDeUmbral>(() => ({ url: `${gateway}/indicadores/avisos`, params: { pagina: pagina(), limite: METAS_POR_PAGINA } }))
}

/** CU-98 · lo que cambia una meta o un umbral. Los errores llegan ya traducidos por el interceptor. */
@Injectable({ providedIn: 'root' })
export class MetasYUmbrales {
  private readonly http = inject(HttpClient)
  private readonly gateway = inject(GATEWAY)

  proponer(e: EntradaMeta): Promise<Meta> {
    return firstValueFrom(this.http.post<Meta>(`${this.gateway}/indicadores/metas`, e, { context: contextoIdempotente() }))
  }

  aprobar(m: Meta): Promise<Meta> {
    return firstValueFrom(this.http.post<Meta>(`${this.gateway}/indicadores/metas/${m.id}/aprobacion`, { version: m.version }, { context: contextoIdempotente() }))
  }

  configurar(codigo: string, e: EntradaAvisoDeUmbral): Promise<AvisoDeUmbral> {
    return firstValueFrom(this.http.put<AvisoDeUmbral>(`${this.gateway}/indicadores/avisos/${encodeURIComponent(codigo)}`, e, { context: contextoIdempotente() }))
  }
}
