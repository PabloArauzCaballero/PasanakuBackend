import { HttpClient, HttpParams } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../nucleo/gateway'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'
import type { CampanaPush } from 'clientes/angular/notificaciones/model/campanaPush'
import type { EntradaCampanaPush } from 'clientes/angular/notificaciones/model/entradaCampanaPush'
import type { ListaDePublicos } from 'clientes/angular/notificaciones/model/listaDePublicos'
import type { MedidaDeCampana } from 'clientes/angular/notificaciones/model/medidaDeCampana'
import type { PaginaDeCampanasPush } from 'clientes/angular/notificaciones/model/paginaDeCampanasPush'
import type { EntradaPoliticaDeCampanas } from 'clientes/angular/notificaciones/model/entradaPoliticaDeCampanas'
import type { PoliticaDeCampanas } from 'clientes/angular/notificaciones/model/politicaDeCampanas'
import type { PublicoDeCampana } from 'clientes/angular/notificaciones/model/publicoDeCampana'
import type { ResultadoDePruebaDeCampana } from 'clientes/angular/notificaciones/model/resultadoDePruebaDeCampana'
import type { ResultadosDeCampana } from 'clientes/angular/notificaciones/model/resultadosDeCampana'
import { textosAvisos } from '../avisos/textos-de-avisos'
import { lotesPorCursor, traducirError } from './lotes-por-cursor'

/**
 * CU-180 a CU-182 · avisos comerciales al teléfono (`/campanas-push` de `notificaciones.yaml`). Este archivo transporta:
 * quién puede qué lo decide el servidor (`PUSH_CAMPANA_GESTIONAR` escribe, `PUSH_CAMPANA_APROBAR` aprueba, nunca la
 * misma persona) y las pantallas solo dejan de ofrecer lo que iba a responder 403.
 *
 * Los enumerados llegan como sus textos: el generador los publica como `enum` y una fila de JSON no lo es.
 */
type EnTexto<T> = { [K in keyof T]: T[K] extends string | undefined ? (T[K] extends string ? `${T[K]}` : `${NonNullable<T[K]>}` | undefined) : T[K] }
export type Aviso = EnTexto<CampanaPush>
export type EntradaDeAviso = EnTexto<EntradaCampanaPush>
export type Publico = EnTexto<PublicoDeCampana>
export type Medida = EnTexto<MedidaDeCampana>
export type Politica = PoliticaDeCampanas

/** Las acciones sin cuerpo sobre un aviso, con el segmento del contrato. */
export type Paso = 'revision' | 'pausa' | 'reanudacion' | 'cancelacion'

export const GESTIONAR_AVISOS = 'PUSH_CAMPANA_GESTIONAR'
export const APROBAR_AVISOS = 'PUSH_CAMPANA_APROBAR'

/** El listado del contrato usa `antesDe` + `antesDeId` y devuelve `proximoAntesDe` + `proximoAntesDeId`. */
export function lotesDeAvisos() {
  return lotesPorCursor<Aviso>('/campanas-push', undefined, {
    parametros: ({ limite, cursor }) => {
      const params = new HttpParams().set('limite', limite)
      return cursor ? params.set('antesDe', cursor.despuesDeFecha).set('antesDeId', cursor.despuesDeId) : params
    },
    aPagina: (cruda) => {
      const p = cruda as PaginaDeCampanasPush
      const siguiente = p.proximoAntesDe && p.proximoAntesDeId ? { despuesDeFecha: p.proximoAntesDe, despuesDeId: p.proximoAntesDeId } : null
      return { items: (p.items ?? []) as Aviso[], siguiente }
    },
  })
}

/** Se llama en contexto de inyección, desde la pantalla. */
export function accionesDeAvisos() {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/campanas-push`
  const context = () => ({ context: contextoIdempotente() })
  // Una ruta escrita por paso: así el control de rutas las compara con el contrato.
  const pasos = {
    revision: (id: string) => http.post<Aviso>(`${base}/${id}/revision`, {}, context()),
    pausa: (id: string) => http.post<Aviso>(`${base}/${id}/pausa`, {}, context()),
    reanudacion: (id: string) => http.post<Aviso>(`${base}/${id}/reanudacion`, {}, context()),
    cancelacion: (id: string) => http.post<Aviso>(`${base}/${id}/cancelacion`, {}, context()),
  }
  return {
    ver: (id: string) => firstValueFrom(http.get<Aviso>(`${base}/${id}`)),
    crear: (e: EntradaDeAviso) => firstValueFrom(http.post<Aviso>(base, e, context())),
    editar: (id: string, edicion: number, e: EntradaDeAviso) => firstValueFrom(http.put<Aviso>(`${base}/${id}`, { ...e, edicion }, context())),
    dar: (id: string, paso: Paso) => firstValueFrom(pasos[paso](id)),
    aprobar: (id: string, edicion: number) => firstValueFrom(http.post<Aviso>(`${base}/${id}/aprobacion`, { edicion }, context())),
    rechazar: (id: string, edicion: number, motivo: string) => firstValueFrom(http.post<Aviso>(`${base}/${id}/rechazo`, { edicion, motivo }, context())),
    probar: async (id: string) => `${(await firstValueFrom(http.post<ResultadoDePruebaDeCampana>(`${base}/${id}/prueba`, {}, context()))).resultado}` as 'ACEPTADA' | 'NO_SALIO',
    resultados: async (id: string) => (await firstValueFrom(http.get<ResultadosDeCampana>(`${base}/${id}/resultados`))).medidas as Medida[],
    publicos: async () => (await firstValueFrom(http.get<ListaDePublicos>(`${base}/publicos`))).items as Publico[],
    politica: () => firstValueFrom(http.get<Politica>(`${base}/politica`)),
    proponerPolitica: (p: EntradaPoliticaDeCampanas) => firstValueFrom(http.post<Politica>(`${base}/politica/propuestas`, p, context())),
    aprobarPolitica: (id: string) => firstValueFrom(http.post<Politica>(`${base}/politica/propuestas/${id}/aprobar`, {}, context())),
    descartarPolitica: (id: string) => firstValueFrom(http.post<Politica>(`${base}/politica/propuestas/${id}/rechazar`, {}, context())),
  }
}

/** El error en palabras: los códigos de avisos ganan; el resto lo traduce el catálogo común. */
export function errorDeAviso(e: unknown): ErrorTraducido {
  const t = traducirError(e)
  const propio = t.codigo ? textosAvisos.errores[t.codigo] : undefined
  return propio ? { ...t, mensaje: propio } : t
}
