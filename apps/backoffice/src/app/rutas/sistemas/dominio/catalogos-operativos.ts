import { HttpClient, httpResource } from '@angular/common/http'
import { inject, type Signal } from '@angular/core'
import type {
  CatalogoOperativoDetalle,
  CatalogoOperativoResumen,
  ElementoCatalogoOperativo,
  EntradaActualizarElementoCatalogo,
  EntradaBajaElementoCatalogo,
  EntradaCrearElementoCatalogo,
  EntradaEditarElementoCatalogo,
} from 'clientes/angular/auditoria'
import { GATEWAY } from '../../../nucleo/gateway'

export type {
  CatalogoOperativoDetalle,
  CatalogoOperativoResumen,
  ElementoCatalogoOperativo,
  EntradaActualizarElementoCatalogo,
  EntradaBajaElementoCatalogo,
  EntradaCrearElementoCatalogo,
  EntradaEditarElementoCatalogo,
}

export function catalogosOperativos() {
  const gateway = inject(GATEWAY)
  return httpResource<CatalogoOperativoResumen[]>(() => `${gateway}/auditoria/catalogos`)
}

export function catalogoOperativo(codigo: Signal<string | null>) {
  const gateway = inject(GATEWAY)
  return httpResource<CatalogoOperativoDetalle>(() => {
    const cod = codigo()
    return cod ? `${gateway}/auditoria/catalogos/${cod}` : undefined
  })
}

export function elementosCatalogo(codigo: Signal<string | null>, activo: Signal<boolean | null>) {
  const gateway = inject(GATEWAY)
  return httpResource<ElementoCatalogoOperativo[]>(() => {
    const cod = codigo()
    if (!cod) return undefined
    const act = activo()
    const params = new URLSearchParams()
    if (act !== null) params.set('activo', String(act))
    const q = params.toString()
    const base = `${gateway}/auditoria/catalogos/${cod}/elementos`
    return q ? `${base}?${q}` : base
  })
}

export function actualizadorElementoCatalogo() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (codigo: string, id: string, entrada: EntradaActualizarElementoCatalogo) =>
    http.patch<ElementoCatalogoOperativo>(
      `${gateway}/auditoria/catalogos/${codigo}/elementos/${id}`,
      entrada,
    )
}

/** POST `/auditoria/catalogos/{codigo}/elementos`: alta persistida, 409 `AP-CU130-11` si el código ya existe. */
export function creadorElementoCatalogo() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (codigo: string, entrada: EntradaCrearElementoCatalogo) =>
    http.post<ElementoCatalogoOperativo>(`${gateway}/auditoria/catalogos/${codigo}/elementos`, entrada)
}

/** PUT con la `version` leída: 409 `AP-CU130-12` si otra persona lo cambió antes. */
export function editorElementoCatalogo() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (codigo: string, id: string, entrada: EntradaEditarElementoCatalogo) =>
    http.put<ElementoCatalogoOperativo>(`${gateway}/auditoria/catalogos/${codigo}/elementos/${id}`, entrada)
}

/** Baja lógica: el elemento deja de listarse y no se puede volver a modificar (409 `AP-CU130-13`). */
export function bajaElementoCatalogo() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return (codigo: string, id: string, entrada: EntradaBajaElementoCatalogo) =>
    http.post<ElementoCatalogoOperativo>(`${gateway}/auditoria/catalogos/${codigo}/elementos/${id}/baja`, entrada)
}
