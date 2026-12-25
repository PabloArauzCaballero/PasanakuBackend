import { HttpClient, httpResource } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { GATEWAY } from '../../../../nucleo/gateway'
import { contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import type { ContenidoDePaquete, ListaDePaquetes, Paquete, PaqueteDelSocio } from './tipos'

/**
 * CU-175 · Los paquetes: qué puede vender y usar un negocio (`publicidad.yaml` 3.0.0). Definirlos y habilitarlos es del
 * operador; los topes los hace cumplir el servidor. Editar exige la versión leída (409 AP-CU175-02).
 */
export function recursoDePaquetes() {
  const gateway = inject(GATEWAY)
  return httpResource<ListaDePaquetes>(() => `${gateway}/socios/paquetes`)
}

/** 404 = todavía no tiene paquete. */
export function recursoDePaqueteDelSocio(socioId: () => string | undefined) {
  const gateway = inject(GATEWAY)
  return httpResource<PaqueteDelSocio>(() => (socioId() ? `${gateway}/socios/${socioId()}/paquete` : undefined))
}

export function accionesDePaquetes() {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/socios`
  const idem = () => ({ context: contextoIdempotente() })
  return {
    crear(codigo: string, contenido: ContenidoDePaquete): Promise<Paquete> {
      return firstValueFrom(http.post<Paquete>(`${base}/paquetes`, { codigo, ...contenido }, idem()))
    },
    editar(paquete: Pick<Paquete, 'paqueteId' | 'version' | 'estado'>, contenido: ContenidoDePaquete): Promise<Paquete> {
      const { paqueteId, version, estado } = paquete
      return firstValueFrom(http.patch<Paquete>(`${base}/paquetes/${paqueteId}`, { version, estado, ...contenido }, idem()))
    },
    habilitar(socioId: string, paqueteId: string, motivo: string | null): Promise<PaqueteDelSocio> {
      return firstValueFrom(http.put<PaqueteDelSocio>(`${base}/${socioId}/paquete`, motivo ? { paqueteId, motivo } : { paqueteId }, idem()))
    },
  }
}

/** Solo lo editable: el servidor rechaza campos que no son de la entrada. */
export function contenidoDe(p: Paquete): ContenidoDePaquete {
  const { nombre, descripcion, maxProductos, maxSucursales, maxUsuarios, incluyeChat, incluyePublicidad, incluyeImportacion, todasLasCategorias, categorias } = p
  return { nombre, descripcion, maxProductos, maxSucursales, maxUsuarios, incluyeChat, incluyePublicidad, incluyeImportacion, todasLasCategorias, categorias }
}

/** Lo que incluye, en frases: se lee igual en la lista, al elegirlo y ya habilitado. */
export function resumenDePaquete(p: ContenidoDePaquete, nombres: ReadonlyMap<string, string>): string[] {
  const tope = (n: number | null | undefined, uno: string, varios: string) => (n == null ? `${varios[0]!.toUpperCase()}${varios.slice(1)} sin tope` : n === 1 ? `Hasta 1 ${uno}` : `Hasta ${n} ${varios}`)
  const incluye = [p.incluyeChat && 'chat con clientes', p.incluyePublicidad && 'publicidad', p.incluyeImportacion && 'carga por planilla'].filter(Boolean)
  return [
    `${tope(p.maxProductos, 'producto', 'productos')} · ${tope(p.maxSucursales, 'sucursal', 'sucursales')} · ${tope(p.maxUsuarios, 'usuario', 'usuarios')}`,
    p.todasLasCategorias ? 'Todas las categorías' : `Categorías: ${p.categorias.map((c) => nombres.get(c) ?? c).join(', ') || 'ninguna'}`,
    incluye.length ? `Incluye ${incluye.join(', ')}` : 'Sin chat, publicidad ni carga por planilla',
  ]
}
