import { HttpClient, HttpParams } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'
import type { AnuncioCompleto } from 'clientes/angular/publicidad/model/anuncioCompleto'
import type { DesempenoDeAnuncio } from 'clientes/angular/publicidad/model/desempenoDeAnuncio'
import type { EntradaAnuncioCompleto } from 'clientes/angular/publicidad/model/entradaAnuncioCompleto'
import type { ImagenDeAnuncio } from 'clientes/angular/publicidad/model/imagenDeAnuncio'
import type { LugarDeAnuncio } from 'clientes/angular/publicidad/model/lugarDeAnuncio'
import type { PaginaDeAnuncios } from 'clientes/angular/publicidad/model/paginaDeAnuncios'
import type { PublicoDeAnuncio } from 'clientes/angular/publicidad/model/publicoDeAnuncio'
import { textosAnuncios } from '../anuncios/textos-de-anuncios'
import type { Moneda } from './contrato-publicidad'
import { lotesPorCursor, traducirError } from './lotes-por-cursor'

/**
 * CU-183 · anuncios (`/anuncios` de `publicidad.yaml`, ADR-087). Este archivo transporta: quién puede qué, qué imagen sirve
 * y qué importes valen lo decide el servidor. Los enumerados llegan como sus textos.
 */
type EnTexto<T> = { [K in keyof T]: T[K] extends string | undefined ? (T[K] extends string ? `${T[K]}` : `${NonNullable<T[K]>}` | undefined) : T[K] }
type Importe = { monto: string; moneda: Moneda }
type ConImportes<T> = Omit<T, 'presupuestoTotal' | 'presupuestoDiario' | 'precio' | 'desempeno'>
export type Desempeno = EnTexto<DesempenoDeAnuncio>
export type Anuncio = EnTexto<ConImportes<AnuncioCompleto>> & { presupuestoTotal: Importe; presupuestoDiario: Importe; precio: Importe; desempeno: Desempeno }
export type EntradaDeAnuncio = EnTexto<EntradaAnuncioCompleto>
export type Imagen = EnTexto<ImagenDeAnuncio>
export type Lugar = EnTexto<LugarDeAnuncio>
export type Publico = EnTexto<PublicoDeAnuncio>

/** Los mismos permisos que acepta el servidor para armar, pausar y reanudar. */
export const ARMAR_ANUNCIOS = ['PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_ADMINISTRAR']
export const APROBAR_ANUNCIOS = 'PUBLICIDAD_APROBAR_CAMPANA'

/** El listado del contrato usa `antesDe` + `antesDeId` y devuelve `proximoAntesDe` + `proximoAntesDeId`. */
export function lotesDeAnuncios() {
  return lotesPorCursor<Anuncio>('/anuncios/campanas', undefined, {
    parametros: ({ limite, cursor }) => {
      const params = new HttpParams().set('limite', limite)
      return cursor ? params.set('antesDe', cursor.despuesDeFecha).set('antesDeId', cursor.despuesDeId) : params
    },
    aPagina: (cruda) => {
      const p = cruda as PaginaDeAnuncios
      const siguiente = p.proximoAntesDe && p.proximoAntesDeId ? { despuesDeFecha: p.proximoAntesDe, despuesDeId: p.proximoAntesDeId } : null
      return { items: (p.items ?? []) as unknown as Anuncio[], siguiente }
    },
  })
}

/** Se llama en contexto de inyección, desde la pantalla. */
export function accionesDeAnuncios() {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/anuncios`
  return {
    lugares: async () => (await firstValueFrom(http.get<{ items: Lugar[] }>(`${base}/lugares`))).items,
    publicos: async () => (await firstValueFrom(http.get<{ items: Publico[] }>(`${base}/publicos`))).items,
    imagenes: async (anuncianteId: string) => (await firstValueFrom(http.get<{ items: Imagen[] }>(`${base}/imagenes`, { params: { anuncianteId } }))).items,
    subirImagen: (e: { anuncianteId: string; titulo: string; texto: string; archivo: File }) => {
      const cuerpo = new FormData()
      cuerpo.set('anuncianteId', e.anuncianteId)
      cuerpo.set('titulo', e.titulo)
      if (e.texto) cuerpo.set('texto', e.texto)
      cuerpo.set('archivo', e.archivo)
      // Un `FormData` no se puede leer para armar la huella: sin decir qué intento es, dos imágenes compartirían la clave.
      const intento = [e.anuncianteId, e.titulo, e.texto, e.archivo.name, e.archivo.size, e.archivo.lastModified].join('|')
      return firstValueFrom(http.post<Imagen>(`${base}/imagenes`, cuerpo, { context: contextoIdempotente(intento) }))
    },
    crear: (e: EntradaDeAnuncio) => firstValueFrom(http.post<Anuncio>(`${base}/campanas`, e, { context: contextoIdempotente() })),
    ver: (id: string) => firstValueFrom(http.get<Anuncio>(`${base}/campanas/${id}`)),
    pausar: (id: string) => firstValueFrom(http.post<Anuncio>(`${base}/campanas/${id}/pausa`, {}, { context: contextoIdempotente() })),
    reanudar: (id: string) => firstValueFrom(http.post<Anuncio>(`${base}/campanas/${id}/reanudacion`, {}, { context: contextoIdempotente() })),
  }
}

/** La imagen como `blob`: un `<img src>` no manda la sesión y este archivo la exige. */
export function pedirImagenDeAnuncio(): (piezaId: string) => Promise<Blob> {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/anuncios`
  return (piezaId) => firstValueFrom(http.get(`${base}/imagenes/${piezaId}/contenido`, { responseType: 'blob' }))
}

/** El error en palabras: los códigos de anuncios ganan; el resto lo traduce el catálogo común. */
export function errorDeAnuncio(e: unknown): ErrorTraducido {
  const t = traducirError(e)
  const propio = t.codigo ? textosAnuncios.errores[t.codigo] : undefined
  return propio ? { ...t, mensaje: propio } : t
}
