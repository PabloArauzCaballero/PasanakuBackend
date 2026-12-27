import { HttpClient, httpResource } from '@angular/common/http'
import { DestroyRef, Injectable, computed, inject, signal } from '@angular/core'
import { firstValueFrom, type Observable } from 'rxjs'
import { codigoDe, mensajeDe } from './errores'
import type { Adjunto, Conversacion, EntradaMensaje, EventoDeConversacion, Mensaje, PaginaDeEventos, PaginaDeMensajes, PreferenciasDeConversacion, Reaccion, Resultado, Silencio } from './modelo'
import { GATEWAY_DE_CHAT } from './puertos'

/** Lo escrito en una conversación y, si hubo, el intento de envío que lo lleva (`idCliente` reusado en el reintento). */
export interface Borrador {
  readonly texto: string
  readonly intento: { readonly idCliente: string; readonly texto: string } | null
}

/**
 * La conversación abierta en la bandeja (CU-152, 153, 154, 156, 157). Lee con `httpResource`;
 * escribe con `HttpClient`. Enviar es idempotente por `idCliente` (UUID generado antes del primer
 * intento y reusado en el reintento): un doble clic o un reintento nunca crea dos mensajes.
 */
@Injectable()
export class ConversacionDatos {
  private readonly http = inject(HttpClient)
  private readonly gateway = inject(GATEWAY_DE_CHAT)

  readonly conversacionId = signal<string | null>(null)
  /** Adjunto → dirección `blob:` de sus bytes, que entrega el servicio (el almacén no es público). Se liberan al cerrar. */
  readonly urls = signal<Readonly<Record<string, string>>>({})
  /** Adjuntos que no llegaron: la burbuja lo dice en vez de quedarse «cargando». */
  readonly sinLlegar = signal<ReadonlySet<string>>(new Set())
  private readonly enCamino = new Set<string>()

  constructor() {
    inject(DestroyRef).onDestroy(() => this.soltarAdjuntos())
  }

  private soltarAdjuntos(): void {
    for (const url of Object.values(this.urls())) URL.revokeObjectURL(url)
    this.urls.set({})
    this.sinLlegar.set(new Set())
    this.enCamino.clear()
  }

  private ruta(sufijo = ''): string {
    return `${this.gateway}/conversaciones/${encodeURIComponent(this.conversacionId() ?? '')}${sufijo}`
  }

  readonly conversacion = httpResource<Conversacion>(() => (this.conversacionId() ? this.ruta() : undefined))
  readonly pagina = httpResource<PaginaDeMensajes>(() => (this.conversacionId() ? { url: this.ruta('/mensajes'), params: { limite: '50' } } : undefined))
  readonly mensajes = computed<Mensaje[]>(() => (this.pagina.hasValue() ? (this.pagina.value()?.elementos ?? []) : []))

  /**
   * Borrador por conversación, con el intento de envío en curso (su `idCliente`). Vive en el servicio y no en
   * la vista: si la vista se recrea (volver a la bandeja en el teléfono, cambiar de conversación y regresar), lo
   * escrito no se pierde (regla 95.3.3) y un reintento del mismo texto reusa el mismo `idCliente`.
   */
  private readonly borradores = new Map<string, Borrador>()

  borradorDe(conversacionId: string | null): Borrador {
    return (conversacionId && this.borradores.get(conversacionId)) || { texto: '', intento: null }
  }

  guardarBorrador(conversacionId: string | null, borrador: Borrador): void {
    if (!conversacionId) return
    if (borrador.texto === '' && !borrador.intento) this.borradores.delete(conversacionId)
    else this.borradores.set(conversacionId, borrador)
  }

  abrir(conversacionId: string | null): void {
    this.conversacionId.set(conversacionId)
    this.soltarAdjuntos()
  }

  recargar(): void {
    this.sinLlegar.set(new Set())
    this.conversacion.reload()
    this.pagina.reload()
  }

  async enviar(entrada: Omit<EntradaMensaje, 'idCliente'>, idCliente: string): Promise<Resultado<Mensaje>> {
    const r = await this.mutar(() => this.http.post<Mensaje>(this.ruta('/mensajes'), { ...entrada, idCliente }))
    if (r.ok) this.agregar(r.valor)
    return r
  }

  async subir(archivo: File, duracionMs?: number): Promise<Resultado<Adjunto>> {
    const datos = new FormData()
    datos.append('archivo', archivo)
    if (duracionMs) datos.append('duracionMs', String(duracionMs))
    return this.mutar(() => this.http.post<Adjunto>(this.ruta('/adjuntos'), datos))
  }

  /** Cada adjunto se pide una sola vez por conversación abierta: son megas, y cada lectura deja rastro. */
  async traerAdjunto(adjuntoId: string): Promise<void> {
    if (this.urls()[adjuntoId] || this.sinLlegar().has(adjuntoId) || this.enCamino.has(adjuntoId)) return
    this.enCamino.add(adjuntoId)
    const de = this.conversacionId()
    const r = await this.mutar(() => this.http.get(this.ruta(`/adjuntos/${encodeURIComponent(adjuntoId)}/contenido`), { responseType: 'blob' }))
    if (this.conversacionId() !== de) return // se abrió otra: lo que llegó ya no es de esta
    this.enCamino.delete(adjuntoId)
    if (r.ok) this.urls.update((u) => ({ ...u, [adjuntoId]: URL.createObjectURL(r.valor) }))
    else this.sinLlegar.update((s) => new Set(s).add(adjuntoId))
  }

  async reaccionar(mensajeId: string, reaccion: Reaccion | null): Promise<Resultado<Mensaje | null>> {
    const url = this.ruta(`/mensajes/${encodeURIComponent(mensajeId)}/reaccion`)
    const r = await this.mutar(() => (reaccion ? this.http.put<Mensaje>(url, { reaccion }) : this.http.delete<null>(url)))
    if (r.ok) {
      if (r.valor) this.agregar(r.valor)
      else this.pagina.reload()
    }
    return r
  }

  async borrar(mensajeId: string, alcance: 'PARA_MI' | 'PARA_TODOS'): Promise<Resultado<null>> {
    const r = await this.mutar(() => this.http.post<null>(this.ruta(`/mensajes/${encodeURIComponent(mensajeId)}/borrado`), { alcance }))
    if (r.ok) this.pagina.reload()
    return r
  }

  async bloquear(bloquear: boolean): Promise<Resultado<Conversacion>> {
    const r = await this.mutar(() => (bloquear ? this.http.put<Conversacion>(this.ruta('/bloqueo'), {}) : this.http.delete<Conversacion>(this.ruta('/bloqueo'))))
    if (r.ok) this.conversacion.set(r.valor)
    return r
  }

  async preferencias(cambio: { silencio?: Silencio; vistoDesactivado?: boolean }): Promise<Resultado<PreferenciasDeConversacion>> {
    const r = await this.mutar(() => this.http.put<PreferenciasDeConversacion>(this.ruta('/preferencias'), cambio))
    if (r.ok) this.conversacion.update((c) => (c ? { ...c, silencio: r.valor } : c))
    return r
  }

  /** Avanza la posición de lectura propia; nunca retrocede (el servidor lo garantiza). */
  async leer(hastaSecuencia: number): Promise<void> {
    if (hastaSecuencia < 1) return
    await this.mutar(() => this.http.post(this.ruta('/lectura'), { hastaSecuencia }))
  }

  /** Eventos posteriores a `desdeVersion` para rellenar un hueco (protocolo: «version > local + 1»). */
  async eventosDesde(conversacionId: string, desdeVersion: number): Promise<Resultado<PaginaDeEventos>> {
    return this.mutar(() => this.http.get<PaginaDeEventos>(`${this.gateway}/conversaciones/${encodeURIComponent(conversacionId)}/eventos`, { params: { desdeVersion: String(desdeVersion) } }))
  }

  /** Un evento de ESTA conversación, ya deduplicado por versión. */
  aplicar(evento: EventoDeConversacion): void {
    if (evento.conversacionId !== this.conversacionId()) return
    switch (evento.tipoEvento) {
      case 'MENSAJE_NUEVO':
        if (evento.mensaje) this.agregar(evento.mensaje)
        return
      case 'ENTREGADO':
      case 'VISTO':
        this.marcarPropios(evento)
        return
      case 'CONVERSACION_ACTUALIZADA':
        this.conversacion.reload()
        return
      default:
        // Borrado, retirado y reacciones cambian el contenido visible: se relee del dueño de los datos.
        this.pagina.reload()
    }
  }

  /**
   * `idCliente` de mensajes propios ya confirmados por el servidor (respuesta o evento `MENSAJE_NUEVO`). Si la
   * respuesta del envío se perdió pero el servidor sí lo guardó, el evento llega igual: la vista lo reconcilia
   * con su intento en curso y no queda «no se pudo enviar» junto al mensaje ya visible (hallazgo 6 de R0).
   */
  readonly confirmados = signal<readonly string[]>([])

  private agregar(m: Mensaje): void {
    if (m.esMio && m.idCliente && !this.confirmados().includes(m.idCliente)) this.confirmados.update((c) => [...c.slice(-49), m.idCliente as string])
    this.pagina.update((p) => {
      if (!p) return p
      const otros = p.elementos.filter((e) => e.mensajeId !== m.mensajeId)
      return { ...p, elementos: [...otros, m].sort((a, b) => a.secuencia - b.secuencia) }
    })
  }

  private marcarPropios(evento: EventoDeConversacion): void {
    const datos = (evento.datos ?? {}) as { lado?: string; hastaSecuencia?: number }
    const hasta = datos.hastaSecuencia ?? 0
    const campo = evento.tipoEvento === 'VISTO' ? 'visto' : 'entregado'
    this.pagina.update((p) => (p ? { ...p, elementos: p.elementos.map((m) => (m.esMio && m.secuencia <= hasta && m.lado !== datos.lado ? { ...m, [campo]: true } : m)) } : p))
  }

  private async mutar<T>(llamada: () => Observable<T>): Promise<Resultado<T>> {
    try {
      return { ok: true, valor: await firstValueFrom(llamada(), { defaultValue: null as T }) }
    } catch (e) {
      const codigo = codigoDe(e)
      return { ok: false, codigo, mensaje: mensajeDe(codigo) }
    }
  }
}
