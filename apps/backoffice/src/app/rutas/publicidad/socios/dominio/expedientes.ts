import { HttpClient, HttpContext, HttpEventType, HttpParams, httpResource } from '@angular/common/http'
import { PendingTasks, computed, inject, signal } from '@angular/core'
import { filter, firstValueFrom, tap } from 'rxjs'
import type { CargaDeListado } from '@aportaya/ui/listado/listado'
import { GATEWAY } from '../../../../nucleo/gateway'
import { CLAVE_IDEMPOTENCIA, contextoIdempotente } from '../../../../nucleo/idempotencia.interceptor'
import { traducirRechazo } from './rechazos'
import type { DatosDelNegocio, DecisionDeExpediente, DocumentoDeSocio, EntradaBeneficiario, ExpedienteDeSocio, ExpedienteEnLista, PaginaDeExpedientes, TipoDeDocumento } from './tipos'

/**
 * CU-143 · El expediente KYB del socio, del lado del operador (`PUBLICIDAD_ANUNCIANTES`), contra `publicidad.yaml` 3.0.0:
 * `listarExpedientesDeSocio` (cursor OPACO `proximoCursor`, `limite` ≤ 50, filtro `estado`), `verExpedienteDeSocio`,
 * `subirDocumentoDeSocio` (multipart, ≤ 10 MB, tipo real por los primeros bytes), `solicitarCribadoDeSocio` y
 * `resolverExpedienteDeSocio`. Ninguna vista inyecta `HttpClient`: todo pasa por acá (gate «sin red en vista»).
 */
export const TAMANO_DE_LOTE_DE_EXPEDIENTES = 50
export const TOPE_DE_ARCHIVO = 10 * 1024 * 1024

/** El listado de la bandeja por lotes: el filtro de estado va al servidor y reinicia el cursor (un cursor vale para su consulta). */
export function lotesDeExpedientes() {
  const http = inject(HttpClient)
  const url = `${inject(GATEWAY)}/socios/expedientes`
  const tareas = inject(PendingTasks)
  const filas = signal<ExpedienteEnLista[]>([])
  const carga = signal<CargaDeListado>({ tipo: 'cargando' })
  const siguiente = signal<string | null>(null)
  const cargandoMas = signal(false)
  const errorDeMas = signal<string | null>(null)
  let filtros: Readonly<Record<string, string>> = {}
  let consulta = 0

  const pedir = (cursor: string | null) => {
    let params = new HttpParams().set('limite', TAMANO_DE_LOTE_DE_EXPEDIENTES)
    for (const [clave, valor] of Object.entries(filtros)) if (valor) params = params.set(clave, valor)
    if (cursor) params = params.set('cursor', cursor)
    return firstValueFrom(http.get<PaginaDeExpedientes>(url, { params }))
  }

  async function primerLote(): Promise<void> {
    const id = ++consulta
    carga.set({ tipo: 'cargando' })
    errorDeMas.set(null)
    try {
      const pagina = await pedir(null)
      if (id !== consulta) return
      filas.set(pagina.items ?? [])
      siguiente.set(pagina.proximoCursor ?? null)
      carga.set({ tipo: 'lista' })
    } catch (e) {
      if (id !== consulta) return
      const t = traducirRechazo(e)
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
      filas.update((actuales) => [...actuales, ...(pagina.items ?? [])])
      siguiente.set(pagina.proximoCursor ?? null)
    } catch (e) {
      if (id === consulta) errorDeMas.set(traducirRechazo(e).mensaje)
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
    recargar(nuevos?: Readonly<Record<string, string>>): void {
      if (nuevos) filtros = nuevos
      void tareas.run(primerLote)
    },
    cargarMas(): void {
      void tareas.run(loteSiguiente)
    },
  }
}

/** Los aprobados sin nadie que administre, en toda la bandeja y no solo en lo cargado (hasta un lote). */
export function recursoSinAdministrador() {
  const gateway = inject(GATEWAY)
  return httpResource<PaginaDeExpedientes>(() => ({ url: `${gateway}/socios/expedientes`, params: { sinAdministrador: true, limite: TAMANO_DE_LOTE_DE_EXPEDIENTES } }))
}

/** La ficha: se vuelve a pedir tras cada acción (invalidación explícita, no recarga de todo). */
export function recursoDeExpediente(socioId: () => string | undefined) {
  const gateway = inject(GATEWAY)
  return httpResource<ExpedienteDeSocio>(() => (socioId() ? `${gateway}/socios/expedientes/${socioId()}` : undefined))
}

export function accionesDeExpediente() {
  const http = inject(HttpClient)
  const base = `${inject(GATEWAY)}/socios/expedientes`
  const idem = () => ({ context: contextoIdempotente() })
  return {
    abrir(datos: DatosDelNegocio): Promise<ExpedienteDeSocio> {
      return firstValueFrom(http.post<ExpedienteDeSocio>(base, datos, idem()))
    },
    /** Con la versión que se leyó: si otra persona guardó antes, 409 AP-CU143-13 y no se pisa nada. */
    editar(socioId: string, version: number, datos: DatosDelNegocio): Promise<ExpedienteDeSocio> {
      return firstValueFrom(http.patch<ExpedienteDeSocio>(`${base}/${socioId}`, { version, ...datos }, idem()))
    },
    /** El correo viaja en el cuerpo, nunca en la URL (regla 90.2.2). */
    designarRepresentante(socioId: string, version: number, correo: string): Promise<ExpedienteDeSocio> {
      return firstValueFrom(http.put<ExpedienteDeSocio>(`${base}/${socioId}/representante-legal`, { version, correo }, idem()))
    },
    declararBeneficiarios(socioId: string, version: number, beneficiarios: EntradaBeneficiario[]): Promise<ExpedienteDeSocio> {
      return firstValueFrom(http.put<ExpedienteDeSocio>(`${base}/${socioId}/beneficiarios`, { version, beneficiarios }, idem()))
    },
    enviarARevision(socioId: string, version: number): Promise<ExpedienteDeSocio> {
      return firstValueFrom(http.post<ExpedienteDeSocio>(`${base}/${socioId}/revision`, { version }, idem()))
    },
    /**
     * Sube un documento informando el avance (0–100). El cuerpo multipart no sirve de huella para la clave por
     * contenido (dos archivos distintos se verían iguales): la clave la genera la vista al ELEGIR el archivo y se
     * reenvía igual si la persona reintenta ese mismo archivo.
     */
    subirDocumento(socioId: string, tipo: TipoDeDocumento, archivo: File, clave: string, avance: (porcentaje: number) => void): Promise<DocumentoDeSocio> {
      const cuerpo = new FormData()
      cuerpo.append('tipo', tipo)
      cuerpo.append('archivo', archivo)
      return firstValueFrom(
        http
          .post<DocumentoDeSocio>(`${base}/${socioId}/documentos`, cuerpo, {
            context: new HttpContext().set(CLAVE_IDEMPOTENCIA, clave),
            reportProgress: true,
            observe: 'events',
          })
          .pipe(
            tap((e) => {
              if (e.type === HttpEventType.UploadProgress && e.total) avance(Math.round((100 * e.loaded) / e.total))
            }),
            filter((e) => e.type === HttpEventType.Response),
          ),
      ).then((r) => r.body as DocumentoDeSocio)
    },
    /** El archivo tal cual; el servidor deja rastro de quién lo abrió. */
    descargarDocumento(socioId: string, documentoId: string): Promise<Blob> {
      return firstValueFrom(http.get(`${base}/${socioId}/documentos/${documentoId}/contenido`, { responseType: 'blob' }))
    },
    /** Uno que puede traer datos de una persona: solo cumplimiento, con el motivo en el cuerpo. */
    abrirReservado(socioId: string, documentoId: string, motivo: string): Promise<Blob> {
      return firstValueFrom(http.post(`${base}/${socioId}/documentos/${documentoId}/apertura`, { motivo: motivo.trim() }, { responseType: 'blob', context: contextoIdempotente() }))
    },
    solicitarCribado(socioId: string): Promise<ExpedienteDeSocio> {
      return firstValueFrom(http.post<ExpedienteDeSocio>(`${base}/${socioId}/cribado`, {}, { context: contextoIdempotente() }))
    },
    resolver(socioId: string, decision: DecisionDeExpediente, motivo: string | null, version: number): Promise<ExpedienteDeSocio> {
      // La versión que se está mirando: si alguien cambió algo en el medio, no se decide a ciegas (409 AP-CU143-13).
      const cuerpo = decision === 'APROBAR' ? { decision, version } : { decision, motivo, version }
      return firstValueFrom(http.post<ExpedienteDeSocio>(`${base}/${socioId}/decision`, cuerpo, { context: contextoIdempotente() }))
    },
  }
}
