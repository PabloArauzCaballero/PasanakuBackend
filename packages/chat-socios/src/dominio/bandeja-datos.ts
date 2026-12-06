import { HttpClient, httpResource } from '@angular/common/http'
import { Injectable, computed, inject, linkedSignal, signal } from '@angular/core'
import { firstValueFrom, type Observable } from 'rxjs'
import { codigoDe, esSinPermiso, mensajeDe } from './errores'
import type { Carpeta, Conversacion, EventoDeConversacion, FiltroDeCarpeta, PaginaDeConversaciones, Resultado } from './modelo'
import { MAXIMO_DE_CARPETAS } from './modelo'
import { GATEWAY_DE_CHAT, SOCIO_DEL_PORTAL } from './puertos'

/**
 * Datos de la bandeja del socio (CU-155): carpetas, conversaciones filtradas y las mutaciones de
 * carpetas. Lee con `httpResource` (signals); escribe con `HttpClient` y vuelve a leer lo que cambió.
 * Ninguna decisión de permisos vive acá: el servidor responde 404 al miembro VENTAS y eso se muestra.
 */
@Injectable()
export class BandejaDatos {
  private readonly http = inject(HttpClient)
  private readonly gateway = inject(GATEWAY_DE_CHAT)
  private readonly socioId = inject(SOCIO_DEL_PORTAL)
  private get base(): string {
    return `${this.gateway}/conversaciones/socios/${encodeURIComponent(this.socioId)}`
  }

  readonly filtro = signal<FiltroDeCarpeta>({ tipo: 'TODAS' })
  readonly soloNoLeidas = signal(false)

  readonly carpetas = httpResource<Carpeta[]>(() => `${this.base}/carpetas`, { defaultValue: [] })

  /** Página de la bandeja: el máximo del contrato (`limite` ≤ 50, `elementos maxItems: 50`). */
  static readonly POR_PAGINA = 50

  private parametros(): Record<string, string> {
    const f = this.filtro()
    const params: Record<string, string> = { limite: String(BandejaDatos.POR_PAGINA) }
    if (f.tipo === 'SIN_CARPETA') params['carpeta'] = 'SIN_CARPETA'
    if (f.tipo === 'CARPETA') params['carpeta'] = f.carpetaId
    if (this.soloNoLeidas()) params['soloNoLeidas'] = 'true'
    return params
  }

  /** Primera página; las siguientes se piden con «Cargar más conversaciones» (`proximoCursor`). */
  readonly bandeja = httpResource<PaginaDeConversaciones>(() => ({ url: `${this.base}/bandeja`, params: this.parametros() }))

  /** Qué se está pidiendo (carpeta y «Solo sin leer»): si cambia, lo cargado antes ya no vale. */
  private readonly clave = computed(() => JSON.stringify([this.filtro(), this.soloNoLeidas()]))

  /**
   * Último valor BUENO de la bandeja para el filtro actual. Una relectura que falla (un 503 tras un evento
   * en vivo) no borra lo que ya se veía (regla 95.2, hallazgo 2 de R0): solo un cambio de filtro lo descarta.
   */
  private readonly ultimaPagina = linkedSignal<{ clave: string; pagina: PaginaDeConversaciones | undefined }, PaginaDeConversaciones | undefined>({
    source: () => ({ clave: this.clave(), pagina: this.bandeja.hasValue() ? this.bandeja.value() : undefined }),
    computation: (s, previo) => s.pagina ?? (previo && previo.source.clave === s.clave ? previo.value : undefined),
  })

  /** Páginas siguientes ya traídas y el cursor de la próxima; un cambio de filtro las descarta. */
  private readonly siguientes = linkedSignal<string, { elementos: Conversacion[]; cursor: string | undefined } | null>({ source: () => this.clave(), computation: () => null })
  readonly cargandoMas = signal(false)
  private readonly proximoCursor = computed(() => {
    const s = this.siguientes()
    return s ? s.cursor : this.ultimaPagina()?.proximoCursor
  })
  readonly hayMas = computed(() => !!this.proximoCursor())

  /**
   * Primera página (la que se relee con cada evento) y después las siguientes, sin repetir: una conversación que
   * subió a la primera página por un mensaje nuevo no aparece dos veces.
   */
  readonly conversaciones = computed<Conversacion[]>(() => {
    const primera = this.ultimaPagina()?.elementos ?? []
    const resto = this.siguientes()?.elementos ?? []
    if (resto.length === 0) return primera
    const vistas = new Set(primera.map((c) => c.conversacionId))
    return [...primera, ...resto.filter((c) => !vistas.has(c.conversacionId))]
  })
  /** Hubo al menos una lectura buena con este filtro. */
  readonly hayDatos = computed(() => this.ultimaPagina() !== undefined)
  /** La relectura falló pero se sigue mostrando lo último bueno: la vista avisa sin tirar nada. */
  readonly fallaAlActualizar = computed(() => !!this.bandeja.error() && this.hayDatos() && !this.sinPermiso())
  readonly sinPermiso = computed(() => esSinPermiso(this.bandeja.error()) || esSinPermiso(this.carpetas.error()))
  readonly carpetasOrdenadas = computed(() => (this.carpetas.hasValue() ? [...this.carpetas.value()].sort((a, b) => a.orden - b.orden || a.nombre.localeCompare(b.nombre)) : []))
  readonly enElTope = computed(() => this.carpetasOrdenadas().length >= MAXIMO_DE_CARPETAS)
  readonly noLeidosTotales = computed(() => this.conversaciones().reduce((t, c) => t + c.noLeidos, 0))

  /** Trae la página siguiente; si mientras tanto cambió el filtro, la respuesta se descarta. */
  async cargarMas(): Promise<Resultado<null>> {
    const cursor = this.proximoCursor()
    if (!cursor || this.cargandoMas()) return { ok: true, valor: null }
    const clave = this.clave()
    this.cargandoMas.set(true)
    try {
      const pagina = await firstValueFrom(this.http.get<PaginaDeConversaciones>(`${this.base}/bandeja`, { params: { ...this.parametros(), cursor } }))
      if (this.clave() === clave) this.siguientes.update((s) => ({ elementos: [...(s?.elementos ?? []), ...pagina.elementos], cursor: pagina.proximoCursor }))
      return { ok: true, valor: null }
    } catch (e) {
      const codigo = codigoDe(e)
      return { ok: false, codigo, mensaje: mensajeDe(codigo) }
    } finally {
      this.cargandoMas.set(false)
    }
  }

  recargar(): void {
    this.carpetas.reload()
    this.bandeja.reload()
  }

  async crearCarpeta(nombre: string): Promise<Resultado<Carpeta>> {
    const orden = Math.min(999, this.carpetasOrdenadas().reduce((m, c) => Math.max(m, c.orden + 1), 0))
    return this.mutar(() => this.http.post<Carpeta>(`${this.base}/carpetas`, { nombre: nombre.trim(), orden }))
  }

  async renombrarCarpeta(carpetaId: string, nombre: string): Promise<Resultado<Carpeta>> {
    return this.mutar(() => this.http.patch<Carpeta>(`${this.base}/carpetas/${encodeURIComponent(carpetaId)}`, { nombre: nombre.trim() }))
  }

  async borrarCarpeta(carpetaId: string): Promise<Resultado<null>> {
    const r = await this.mutar(() => this.http.delete<null>(`${this.base}/carpetas/${encodeURIComponent(carpetaId)}`))
    const f = this.filtro()
    if (r.ok && f.tipo === 'CARPETA' && f.carpetaId === carpetaId) this.filtro.set({ tipo: 'TODAS' })
    return r
  }

  /** `carpetaId` null saca la conversación de su carpeta (el contrato lo pide sin el campo). */
  async mover(conversacionId: string, carpetaId: string | null): Promise<Resultado<null>> {
    const cuerpo = carpetaId ? { carpetaId } : {}
    return this.mutar(() => this.http.put<null>(`${this.gateway}/conversaciones/${encodeURIComponent(conversacionId)}/carpeta`, cuerpo))
  }

  /**
   * Un evento ya deduplicado (la decisión APLICAR es de quien lo recibe). La bandeja solo necesita
   * saber que algo cambió en una conversación: lo nuevo se pide de nuevo al dueño de los datos
   * (regla 98.4.2), no se reconstruye a mano en el cliente.
   */
  alCambiar(evento: EventoDeConversacion): void {
    if (evento.tipoEvento === 'ENTREGADO' || evento.tipoEvento === 'VISTO' || evento.tipoEvento === 'REACCION') return
    this.bandeja.reload()
    if (evento.tipoEvento === 'MENSAJE_NUEVO' || evento.tipoEvento === 'CONVERSACION_ACTUALIZADA') this.carpetas.reload()
  }

  private async mutar<T>(llamada: () => Observable<T>): Promise<Resultado<T>> {
    try {
      const valor = await firstValueFrom(llamada(), { defaultValue: null as T })
      this.recargar()
      return { ok: true, valor }
    } catch (e) {
      const codigo = codigoDe(e)
      return { ok: false, codigo, mensaje: mensajeDe(codigo) }
    }
  }
}
