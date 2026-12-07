import { HttpClient } from '@angular/common/http'
import { PendingTasks, computed, inject, signal } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { DefaultService } from 'clientes/angular/conversaciones/api/default.service'
import type { Denuncia } from 'clientes/angular/conversaciones/model/denuncia'
import type { DenunciaParaModerar } from 'clientes/angular/conversaciones/model/denunciaParaModerar'
import { EntradaResolucionDecisionEnum } from 'clientes/angular/conversaciones/model/entradaResolucion'
import { mensajeDe, type ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'

/**
 * CU-158 · Moderar las denuncias de mensajes del chat (MKT Ola 3 · H3.S5.M2). Todo pasa por el **cliente Angular generado**
 * de `servicios/conversaciones/src/main/resources/openapi/conversaciones.yaml` (`DefaultService`): nada de URLs a mano.
 *
 * - `listarDenunciasDeMensajes` — `GET /conversaciones/denuncias?estado&limite&cursor`; exige `CONVERSACIONES_MODERAR`; cada
 *   lectura queda en el registro de acceso a datos del servidor (regla 90.2.7). Pagina por cursor opaco (`proximoCursor`).
 * - `resolverDenunciaDeMensaje` — `POST /conversaciones/denuncias/{denunciaId}/resolucion` `{decision, motivo}`. PROCEDENTE retira
 *   el mensaje (RETIRADO) e IMPROCEDENTE lo devuelve a VISIBLE: **ocultar y restaurar son la resolución**, el contrato no tiene
 *   otra operación de moderación. Resolver una ya resuelta es 409 `AP-CU158-03`.
 *
 * El servidor decide siempre (la pantalla no es una barrera de autorización); el cliente solo muestra lo que el servidor confirma.
 */
export type EstadoDeDenuncia = 'ABIERTA' | 'PROCEDENTE' | 'IMPROCEDENTE'
export type DecisionDeDenuncia = 'PROCEDENTE' | 'IMPROCEDENTE'
export type { Denuncia, DenunciaParaModerar }

/** El contrato admite 1–50; 20 es su valor por omisión y alcanza para revisar una cola sin cargar de más. */
export const TAMANO_DE_LOTE = 20
export const MOTIVO_MAXIMO = 500

export const DENUNCIA_YA_RESUELTA = 'AP-CU158-03'

/** Lo que el catálogo general de `nucleo/errores.ts` no traduce todavía (códigos de CU-158). Nunca el cuerpo crudo del backend. */
const ERRORES_DEL_CHAT: Readonly<Record<string, string>> = {
  [DENUNCIA_YA_RESUELTA]: 'Esta denuncia ya la resolvió otra persona. Actualizá la lista para ver cómo quedó.',
  'AP-VAL-02': 'El filtro de la lista no es válido. Quitalo y volvé a intentar.',
}

export function traducirErrorDelChat(e: unknown): ErrorTraducido {
  if (e && typeof e === 'object' && typeof (e as ErrorTraducido).mensaje === 'string') {
    const t = e as ErrorTraducido
    const propio = t.codigo ? ERRORES_DEL_CHAT[t.codigo] : undefined
    return propio ? { ...t, mensaje: propio } : t
  }
  return { mensaje: mensajeDe(undefined, 500) }
}

export type CargaDeDenuncias = { tipo: 'cargando' } | { tipo: 'lista' } | { tipo: 'error'; mensaje: string; idPeticion?: string }

/**
 * La cola por lotes. Cambiar el estado vuelve a pedir desde el primer lote (un cursor solo vale para la consulta que lo produjo)
 * y una respuesta atrasada de una consulta vieja se descarta. Debe llamarse en contexto de inyección.
 */
export function denunciasDelChat() {
  const api = new DefaultService(inject(HttpClient), inject(GATEWAY))
  const tareas = inject(PendingTasks)
  const filas = signal<DenunciaParaModerar[]>([])
  const carga = signal<CargaDeDenuncias>({ tipo: 'cargando' })
  const siguiente = signal<string | null>(null)
  const cargandoMas = signal(false)
  const errorDeMas = signal<string | null>(null)
  // Señal, no variable: la pantalla deriva de acá su texto de vacío y la cola que quita filas resueltas.
  const estado = signal<EstadoDeDenuncia>('ABIERTA')
  let consulta = 0

  const pedir = (cursor: string | null) => firstValueFrom(api.listarDenunciasDeMensajes(estado(), TAMANO_DE_LOTE, cursor ?? undefined))

  async function primerLote(): Promise<void> {
    const id = ++consulta
    carga.set({ tipo: 'cargando' })
    errorDeMas.set(null)
    try {
      const pagina = await pedir(null)
      if (id !== consulta) return
      filas.set(pagina.elementos)
      siguiente.set(pagina.proximoCursor ?? null)
      carga.set({ tipo: 'lista' })
    } catch (e) {
      if (id !== consulta) return
      const t = traducirErrorDelChat(e)
      filas.set([])
      siguiente.set(null)
      carga.set({ tipo: 'error', mensaje: t.mensaje, idPeticion: t.trazaId })
    }
  }

  async function loteSiguiente(): Promise<void> {
    const cursor = siguiente()
    if (!cursor || cargandoMas()) return
    const id = consulta
    cargandoMas.set(true)
    errorDeMas.set(null)
    try {
      const pagina = await pedir(cursor)
      if (id !== consulta) return
      filas.update((actuales) => [...actuales, ...pagina.elementos])
      siguiente.set(pagina.proximoCursor ?? null)
    } catch (e) {
      // Lo ya cargado se queda: falló el lote nuevo, no la lista.
      if (id === consulta) errorDeMas.set(traducirErrorDelChat(e).mensaje)
    } finally {
      if (id === consulta) cargandoMas.set(false)
    }
  }

  return {
    filas: filas.asReadonly(),
    carga: carga.asReadonly(),
    hayMas: computed(() => siguiente() !== null),
    cargandoMas: cargandoMas.asReadonly(),
    errorDeMas: errorDeMas.asReadonly(),
    estado: estado.asReadonly(),
    /** Vuelve a pedir desde el primer lote; con `nuevo`, con ese estado. */
    recargar(nuevo?: EstadoDeDenuncia): void {
      if (nuevo) estado.set(nuevo)
      void tareas.run(primerLote)
    },
    cargarMas(): void {
      void tareas.run(loteSiguiente)
    },
    /** Solo tras el 2xx: la denuncia resuelta sale de la cola de abiertas sin esperar a recargar. */
    quitar(denunciaId: string): void {
      filas.update((actuales) => actuales.filter((d) => d.denuncia.denunciaId !== denunciaId))
    },
    /** `motivo` obligatorio (1–500). La clave de idempotencia la gobierna el contenido: repetir lo mismo no duplica. */
    resolver(denunciaId: string, decision: DecisionDeDenuncia, motivo: string): Promise<Denuncia> {
      const enumerada = decision === 'PROCEDENTE' ? EntradaResolucionDecisionEnum.Procedente : EntradaResolucionDecisionEnum.Improcedente
      return firstValueFrom(api.resolverDenunciaDeMensaje(denunciaId, { decision: enumerada, motivo }, 'body', false, { context: contextoIdempotente() }))
    },
  }
}
