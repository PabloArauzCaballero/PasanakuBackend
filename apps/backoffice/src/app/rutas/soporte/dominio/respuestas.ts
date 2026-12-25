import { HttpClient } from '@angular/common/http'
import { computed, inject, signal } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { DefaultService } from 'clientes/angular/conversaciones/api/default.service'
import type { CategoriaDeTicket } from 'clientes/angular/conversaciones/model/categoriaDeTicket'
import type { PaginaDeVersiones } from 'clientes/angular/conversaciones/model/paginaDeVersiones'
import type { RespuestaGuardada } from 'clientes/angular/conversaciones/model/respuestaGuardada'
import type { VersionDeRespuesta } from 'clientes/angular/conversaciones/model/versionDeRespuesta'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'
import { traducir, type Categoria } from './cu161-tickets'

export type Respuesta = RespuestaGuardada
export type Version = VersionDeRespuesta
export type PaginaDeCambios = PaginaDeVersiones
/** Usarlas es de quien atiende; crear, cambiar y archivar, de la jefatura: es texto que sale a nombre de la empresa. */
export const EDITA_RESPUESTAS = 'RESPUESTA_SOPORTE_EDITAR'
/** Lo que se escribe. `version`: la que se estaba viendo; 0 al crear. */
export type BorradorDeRespuesta = { id: string; titulo: string; texto: string; categoria: Categoria | ''; version: number }
export const TITULO_MINIMO = 3
export const TITULO_MAXIMO = 80

const normal = (t: string) => t.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase()

/** Las que contienen lo buscado; las del tema del ticket, primero. */
export function buscarRespuestas(todas: readonly Respuesta[], buscado: string, tema?: Categoria): Respuesta[] {
  const q = normal(buscado.trim())
  const halladas = todas.filter((r) => normal(`${r.titulo} ${r.texto}`).includes(q))
  return tema ? [...halladas].sort((a, b) => Number(b.categoria === tema) - Number(a.categoria === tema)) : halladas
}

/** CU-161 · Los textos que el equipo reutiliza. Debe llamarse en contexto de inyección. */
export function respuestasDelEquipo() {
  const api = new DefaultService(inject(HttpClient), inject(GATEWAY))
  const lista = signal<readonly Respuesta[] | null>(null)
  const error = signal<ErrorTraducido | null>(null)
  const cargar = async (): Promise<void> => {
    error.set(null)
    try {
      lista.set((await firstValueFrom(api.listarRespuestasGuardadas())).elementos)
    } catch (e) {
      error.set(traducir(e))
    }
  }
  return {
    todas: computed(() => lista() ?? []),
    cargando: computed(() => lista() === null && !error()),
    error: error.asReadonly(),
    cargar,
    async guardar(b: BorradorDeRespuesta): Promise<void> {
      const categoria = (b.categoria || undefined) as CategoriaDeTicket | undefined
      await firstValueFrom(api.guardarRespuesta(b.id, { titulo: b.titulo, texto: b.texto, categoria, version: b.version }))
      await cargar()
    },
    cambios: (id: string, antesDe?: number): Promise<PaginaDeCambios> => firstValueFrom(api.listarVersionesDeRespuesta(id, 20, antesDe)),
    async archivar(id: string): Promise<void> {
      await firstValueFrom(api.archivarRespuesta(id))
      await cargar()
    },
  }
}
