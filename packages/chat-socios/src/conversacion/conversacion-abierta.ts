import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, untracked } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { ConversacionDatos } from '../dominio/conversacion-datos'
import type { Mensaje, Reaccion, Resultado, Silencio } from '../dominio/modelo'
import { BarraDeComposicion } from './barra-de-composicion'
import { Burbuja } from './burbuja'
import { DialogoDeBorrado, type AlcanceDeBorrado } from './dialogo-de-borrado'
import { OpcionesDeConversacion } from './opciones-de-conversacion'

type Estado = 'cargando' | 'error' | 'vacio' | 'datos'

/**
 * CONTENEDOR de la conversación abierta (CU-152, 153, 154, 156, 157). Usa el `ConversacionDatos`
 * que provee la bandeja; todo lo que pinta son piezas presentacionales. Enviar es idempotente:
 * el `idCliente` se genera una vez por borrador y se reusa en el reintento del MISMO texto.
 */
@Component({
  selector: 'ap-chat-conversacion-abierta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, BarraDeComposicion, Burbuja, DialogoDeBorrado, DialogoDeConfirmacion, Esqueleto, EstadoDeError, EstadoVacio, OpcionesDeConversacion],
  templateUrl: './conversacion-abierta.html',
  styleUrl: './conversacion-abierta.css',
})
export class ConversacionAbierta {
  protected readonly datos = inject(ConversacionDatos)
  readonly nombreCliente = input.required<string>()

  protected readonly estado = computed<Estado>(() => {
    if (this.datos.pagina.error()) return 'error'
    if (!this.datos.pagina.hasValue()) return 'cargando'
    return this.datos.mensajes().length === 0 ? 'vacio' : 'datos'
  })
  protected readonly bloqueada = computed(() => {
    const c = this.datos.conversacion.hasValue() ? this.datos.conversacion.value() : undefined
    return !!c && (c.bloqueadaPorMi || c.bloqueadaPorElOtroLado)
  })
  protected readonly motivoBloqueo = computed(() => {
    const c = this.datos.conversacion.hasValue() ? this.datos.conversacion.value() : undefined
    if (c?.bloqueadaPorElOtroLado) return 'El cliente bloqueó esta conversación: no se pueden enviar mensajes.'
    if (c?.bloqueadaPorMi) return 'Bloqueaste esta conversación. Desbloqueala desde las opciones para volver a escribir.'
    return null
  })

  // Envío: borrador preservado ante un fallo, error pegado al campo, botón bloqueado mientras va.
  protected readonly borrador = signal('')
  protected readonly enviando = signal(false)
  protected readonly errorDeEnvio = signal<string | undefined>(undefined)
  private intento: { idCliente: string; texto: string } | null = null

  // Acciones con diálogo o con aviso.
  protected readonly borrando = signal<Mensaje | null>(null)
  protected readonly confirmandoBloqueo = signal(false)
  protected readonly ocupado = signal(false)
  protected readonly errorDelDialogo = signal<string | undefined>(undefined)
  protected readonly aviso = signal<{ tono: 'ok' | 'error'; texto: string } | null>(null)
  private leidoHasta = 0

  constructor() {
    // Cambió de conversación: lo escrito en otra no se arrastra; se recupera lo que esta ya tenía escrito.
    effect(() => {
      const id = this.datos.conversacionId()
      untracked(() => {
        const guardado = this.datos.borradorDe(id)
        this.borrador.set(guardado.texto)
        this.intento = guardado.intento
        this.errorDeEnvio.set(undefined)
        this.aviso.set(null)
        this.leidoHasta = 0
      })
    })
    // Cada cambio del borrador se guarda en su conversación (sobrevive a que esta vista se destruya).
    effect(() => {
      const texto = this.borrador()
      untracked(() => this.datos.guardarBorrador(this.datos.conversacionId(), { texto, intento: this.intento }))
    })
    // El servidor confirmó (por evento) el mensaje del intento en curso: lo escrito ya salió, no hay error que mostrar.
    effect(() => {
      const confirmados = this.datos.confirmados()
      untracked(() => {
        if (this.intento && confirmados.includes(this.intento.idCliente)) this.darPorEnviado()
      })
    })
    // Adjuntos: se piden los bytes de cada uno y se guardan mientras la conversación está abierta.
    effect(() => {
      for (const m of this.datos.mensajes()) if (m.adjunto && m.estado === 'VISIBLE') void this.datos.traerAdjunto(m.adjunto.adjuntoId)
    })
    // Lectura: avanza la posición hasta el último mensaje cargado; nunca la repite ni la retrocede.
    effect(() => {
      const ultima = this.datos.mensajes().reduce((max, m) => Math.max(max, m.secuencia), 0)
      if (ultima > this.leidoHasta) {
        this.leidoHasta = ultima
        void this.datos.leer(ultima)
      }
    })
  }

  protected async enviar(texto: string): Promise<void> {
    if (this.enviando()) return
    const conversacionId = this.datos.conversacionId()
    if (!this.intento || this.intento.texto !== texto) this.intento = { idCliente: crypto.randomUUID(), texto }
    this.enviando.set(true)
    this.errorDeEnvio.set(undefined)
    const intento = this.intento
    try {
      const r = await this.datos.enviar({ tipo: 'TEXTO', texto }, intento.idCliente)
      if (this.datos.conversacionId() !== conversacionId) {
        // La persona cambió de conversación mientras salía: el resultado se guarda en la de origen, no en la abierta.
        this.datos.guardarBorrador(conversacionId, r.ok ? { texto: '', intento: null } : { texto, intento })
        return
      }
      // Respuesta perdida pero el mensaje ya llegó por evento con este idCliente: se da por enviado.
      if (r.ok || this.datos.confirmados().includes(intento.idCliente)) {
        if (this.intento === intento) this.darPorEnviado()
        return
      }
      this.errorDeEnvio.set(r.mensaje)
      this.datos.guardarBorrador(conversacionId, { texto: this.borrador(), intento: this.intento })
    } finally {
      this.enviando.set(false)
    }
  }

  /** El intento salió. El campo se vacía solo si sigue diciendo lo enviado: lo que la persona editó después no se pierde. */
  private darPorEnviado(): void {
    const enviado = this.intento?.texto
    this.intento = null
    this.errorDeEnvio.set(undefined)
    if (this.borrador().trim() === enviado) this.borrador.set('')
    this.datos.guardarBorrador(this.datos.conversacionId(), { texto: this.borrador(), intento: null })
  }

  protected async reaccionar(e: { mensaje: Mensaje; reaccion: Reaccion | null }): Promise<void> {
    const r = await this.datos.reaccionar(e.mensaje.mensajeId, e.reaccion)
    if (!r.ok) this.aviso.set({ tono: 'error', texto: r.mensaje })
  }

  protected abrirBorrado(m: Mensaje): void {
    this.errorDelDialogo.set(undefined)
    this.borrando.set(m)
  }

  protected async borrar(alcance: AlcanceDeBorrado): Promise<void> {
    const m = this.borrando()
    if (!m) return
    const r = await this.ocupar(() => this.datos.borrar(m.mensajeId, alcance), true)
    if (r) {
      this.borrando.set(null)
      this.aviso.set({ tono: 'ok', texto: alcance === 'PARA_TODOS' ? 'Mensaje borrado para todos.' : 'Mensaje borrado para vos.' })
    }
  }

  protected async cambiarBloqueo(bloquear: boolean): Promise<void> {
    if (bloquear && !this.confirmandoBloqueo()) {
      this.confirmandoBloqueo.set(true)
      return
    }
    const r = await this.ocupar(() => this.datos.bloquear(bloquear), false)
    this.confirmandoBloqueo.set(false)
    if (r) this.aviso.set({ tono: 'ok', texto: bloquear ? `Bloqueaste a ${this.nombreCliente()}.` : `Desbloqueaste a ${this.nombreCliente()}.` })
  }

  protected silenciar(silencio: Silencio): Promise<boolean> {
    return this.ocupar(() => this.datos.preferencias({ silencio }), false)
  }

  protected apagarVisto(vistoDesactivado: boolean): Promise<boolean> {
    return this.ocupar(() => this.datos.preferencias({ vistoDesactivado }), false)
  }

  /** Una mutación por vez; el error va al diálogo abierto o, si no hay, a un aviso visible. */
  private async ocupar(accion: () => Promise<Resultado<unknown>>, enDialogo: boolean): Promise<boolean> {
    if (this.ocupado()) return false
    this.ocupado.set(true)
    this.errorDelDialogo.set(undefined)
    try {
      const r = await accion()
      if (!r.ok) {
        if (enDialogo) this.errorDelDialogo.set(r.mensaje)
        else this.aviso.set({ tono: 'error', texto: r.mensaje })
      }
      return r.ok
    } finally {
      this.ocupado.set(false)
    }
  }
}
