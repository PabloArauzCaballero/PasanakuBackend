import { HttpClient } from '@angular/common/http'
import { PendingTasks, computed, inject, signal } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { DefaultService } from 'clientes/angular/conversaciones/api/default.service'
import { AsignacionDeTicket } from 'clientes/angular/conversaciones/model/asignacionDeTicket'
import { CategoriaDeTicket } from 'clientes/angular/conversaciones/model/categoriaDeTicket'
import { EstadoDeTicket } from 'clientes/angular/conversaciones/model/estadoDeTicket'
import { PrioridadDeTicket } from 'clientes/angular/conversaciones/model/prioridadDeTicket'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'
import { traducir, type Asignacion, type Categoria, type Estado, type Prioridad, type Ticket } from './cu161-tickets'

export const LOTE = 25

export type Consulta = { asignacion: Asignacion; estado?: Estado; prioridad?: Prioridad; categoria?: Categoria; soloVencidos: boolean }
export type Carga = { tipo: 'cargando' } | { tipo: 'lista' } | { tipo: 'error'; error: ErrorTraducido }

/** El valor del enum generado, o nada si la URL trae algo que el contrato no conoce. */
const enumDe = <T extends string>(valores: Record<string, T>, v: string | undefined): T | undefined => Object.values(valores).find((x) => x === v)

/**
 * CU-161 · La bandeja, por lotes. Los filtros los aplica el servidor y el orden también (lo que vence antes, primero): acá no
 * se reordena nada. Una respuesta atrasada de una consulta vieja se descarta. Debe llamarse en contexto de inyección.
 */
export function bandejaDeSoporte() {
  const api = new DefaultService(inject(HttpClient), inject(GATEWAY))
  const tareas = inject(PendingTasks)
  const filas = signal<Ticket[]>([])
  const carga = signal<Carga>({ tipo: 'cargando' })
  const siguiente = signal<string | undefined>(undefined)
  const cargandoMas = signal(false)
  const errorDeMas = signal<ErrorTraducido | null>(null)
  let consulta: Consulta = { asignacion: 'SIN_ASIGNAR', soloVencidos: false }
  let vuelta = 0
  let enCurso: Promise<void> = Promise.resolve()

  const pedir = (cursor?: string) => {
    const estado = enumDe(EstadoDeTicket, consulta.estado)
    return firstValueFrom(
      api.listarBandejaDeSoporte(
        estado ? [estado] : undefined,
        enumDe(PrioridadDeTicket, consulta.prioridad),
        enumDe(CategoriaDeTicket, consulta.categoria),
        enumDe(AsignacionDeTicket, consulta.asignacion),
        consulta.soloVencidos,
        LOTE,
        cursor,
      ),
    )
  }

  async function primero(silencioso: boolean): Promise<void> {
    const yo = ++vuelta
    if (!silencioso) carga.set({ tipo: 'cargando' })
    errorDeMas.set(null)
    try {
      const p = await pedir()
      if (yo !== vuelta) return
      filas.set(p.elementos)
      siguiente.set(p.proximoCursor)
      carga.set({ tipo: 'lista' })
    } catch (e) {
      if (yo !== vuelta) return
      // Refrescar en silencio no puede vaciar lo que el operador está mirando.
      if (silencioso && carga().tipo === 'lista') return errorDeMas.set(traducir(e))
      filas.set([])
      siguiente.set(undefined)
      carga.set({ tipo: 'error', error: traducir(e) })
    }
  }

  const leer = (silencioso: boolean): void => tareas.run(() => (enCurso = primero(silencioso)))

  /** Si la primera página del servidor ya no es la que se ve. No mueve la lista: solo dice si hay que ofrecer actualizar. */
  async function hayCambios(): Promise<boolean> {
    await enCurso
    if (carga().tipo !== 'lista') return false
    const yo = vuelta
    const huella = (ts: readonly Ticket[]) => ts.map((t) => `${t.ticketId}:${t.version}`).join()
    try {
      const p = await pedir()
      return yo === vuelta && huella(p.elementos) !== huella(filas().slice(0, LOTE))
    } catch {
      // Sin poder comparar, se ofrece actualizar: es peor callar un ticket nuevo.
      return yo === vuelta
    }
  }

  async function mas(): Promise<void> {
    const cursor = siguiente()
    if (!cursor || cargandoMas()) return
    const yo = vuelta
    cargandoMas.set(true)
    errorDeMas.set(null)
    try {
      const p = await pedir(cursor)
      if (yo !== vuelta) return
      const vistos = new Set(filas().map((t) => t.ticketId))
      filas.update((a) => [...a, ...p.elementos.filter((t) => !vistos.has(t.ticketId))])
      siguiente.set(p.proximoCursor)
    } catch (e) {
      if (yo === vuelta) errorDeMas.set(traducir(e))
    } finally {
      cargandoMas.set(false)
    }
  }

  return {
    filas: filas.asReadonly(),
    carga: carga.asReadonly(),
    hayMas: computed(() => siguiente() !== undefined),
    cargandoMas: cargandoMas.asReadonly(),
    errorDeMas: errorDeMas.asReadonly(),
    consultar(nueva: Consulta): void {
      consulta = nueva
      leer(false)
    },
    recargar: (): void => leer(false),
    refrescar: (): void => leer(true),
    hayCambios,
    cargarMas: (): void => void tareas.run(mas),
  }
}
