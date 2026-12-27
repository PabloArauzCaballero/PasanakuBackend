import { ChangeDetectionStrategy, Component, DestroyRef, computed, effect, inject, input, signal, untracked, viewChild } from '@angular/core'
import { takeUntilDestroyed } from '@angular/core/rxjs-interop'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { CodigoCopiable } from '@aportaya/ui/codigo-copiable/codigo-copiable'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import { Tarjeta } from '@aportaya/ui/tarjeta/tarjeta'
import { Sesion } from '../../../nucleo/sesion'
import { Vencimiento } from '../bandeja/vencimiento'
import { AvisosDeSoporte } from '../dominio/avisos-de-soporte'
import { equipoDeSoporte } from '../dominio/equipo'
import { fichaDeTicket } from '../dominio/ficha'
import { TEXTO_MAXIMO, traducir, type Prioridad, type Resolucion } from '../dominio/cu161-tickets'
import { CATEGORIAS, ESTADOS, PRIORIDADES, REFERENCIAS, textosDeSoporte } from '../textos'
import { AvisoDeSuspension } from './aviso-de-suspension'
import type { MonedaDeStepUp } from '../../sistemas/dominio/paso-de-seguridad-v2'
import { DialogoDeActo, type Acto, type DatosDelActo } from './dialogo-de-acto'
import { ElegirRespuesta } from './elegir-respuesta'
import { EncuestaDelTicket } from './encuesta-del-ticket'
import { HiloDelTicket } from './hilo-del-ticket'
import { PanelInterno } from './panel-interno'
import { ReclamoDeEntrega } from './reclamo-de-entrega'
import { Redactor } from './redactor'

const MINUTO = 60_000

/**
 * CU-161 — **Un ticket.** A la izquierda, lo que la persona ve; a la derecha, lo que solo ve el equipo. Responder exige tenerlo
 * a nombre propio y el servidor lo vuelve a exigir: acá solo se explica por qué no se puede.
 */
@Component({
  selector: 'ap-pantalla-de-ticket',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AvisoDeSuspension, Boton, CabeceraDePagina, ChipEstado, CodigoCopiable, DialogoDeActo, ElegirRespuesta, EncuestaDelTicket, Esqueleto, EstadoDeError, Fecha, HiloDelTicket, Icono, PanelInterno, ReclamoDeEntrega, Redactor, RouterLink, Tarjeta, Vencimiento],
  providers: [AvisosDeSoporte],
  templateUrl: './pantalla-de-ticket.html',
  styleUrl: './pantalla-de-ticket.css',
})
export class PantallaDeTicket {
  readonly ticketId = input.required<string>()
  protected readonly t = textosDeSoporte.ficha
  protected readonly a = textosDeSoporte.acciones
  protected readonly eyebrow = textosDeSoporte.eyebrow
  protected readonly maximo = TEXTO_MAXIMO
  protected readonly ficha = fichaDeTicket(() => this.ticketId())
  protected readonly equipo = equipoDeSoporte()
  protected readonly avisos = inject(AvisosDeSoporte)
  private readonly sesion = inject(Sesion)
  private readonly dialogo = viewChild(DialogoDeActo)
  protected readonly ahora = signal(Date.now())
  protected readonly ocupado = signal<string | null>(null)
  protected readonly fallo = signal<string | null>(null)
  protected readonly estado = computed(() => ESTADOS[this.ficha.ticket()?.estado ?? 'ABIERTO'])
  protected readonly prioridad = computed(() => PRIORIDADES[this.ficha.ticket()?.prioridad ?? 'MEDIA'])
  protected readonly categoria = computed(() => CATEGORIAS[this.ficha.ticket()?.categoria ?? 'OTRO'])
  protected readonly referencia = computed(() => REFERENCIAS[this.ficha.ticket()?.referencia?.tipo ?? 'MOVIMIENTO'])
  /** La ficha de la persona vive en Cumplimiento y pide su propio permiso y su justificación (CU-134). */
  /** CU-162: confirma quien ya autoriza devoluciones; el servidor lo vuelve a exigir. */
  protected readonly puedeConfirmar = computed(() => this.sesion.puede('RECLAMO_DE_ENTREGA_CONFIRMAR'))
  /** Sin TICKET_ATENDER la ficha es de lectura: quien solo confirma un reclamo no actúa sobre el ticket. */
  protected readonly atiende = computed(() => this.sesion.puede('TICKET_ATENDER'))
  protected readonly puedeVerPersona = computed(() => this.sesion.puede('PARTICIPANTES_LEER'))
  /** Por qué no se puede responder; vacío si se puede. */
  protected readonly impedimento = computed(() => {
    const t = this.ficha.ticket()
    if (!t || t.estado === 'CERRADO') return this.t.cerrado
    if (!this.atiende()) return this.t.soloLectura
    if (t.asignadoAMi) return ''
    return t.operador ? this.t.deOtro(t.operador.alias) : this.t.sinTomar
  })
  /** Con un reclamo de entrega abierto el ticket no se pausa ni se cierra: primero se decide (CU-162). */
  protected readonly reclamoAbierto = computed(() => {
    const estado = this.ficha.ticket()?.reclamoDeEntrega?.estado
    return estado === 'ESPERANDO_CLIENTE' || estado === 'EN_REVISION'
  })
  /** CU-162 · lo que firma el segundo factor de quien confirma: ese reclamo y ese importe. */
  protected readonly atadura = computed(() => {
    const r = this.ficha.ticket()?.reclamoDeEntrega
    return r ? { acto: 'CONFIRMAR_RECLAMO_DE_ENTREGA' as const, recurso: r.reclamoId, monto: r.monto, moneda: r.moneda as MonedaDeStepUp } : null
  })
  /** Lo último lo dijo la persona: ponerla a esperar exige contestarle (el servidor lo vuelve a exigir). */
  protected readonly debeRespuesta = computed(() => this.ficha.mensajes().at(-1)?.lado !== 'SOPORTE')
  protected readonly respuesta = signal('')
  protected readonly responder = (texto: string, idCliente: string) => this.ficha.responder(texto, idCliente)
  protected readonly anotar = (texto: string, idCliente: string) => this.ficha.anotar(texto, idCliente)
  protected readonly ejecutar = (acto: Acto, d: DatosDelActo): Promise<unknown> => {
    switch (acto) {
      case 'reasignar':
        return this.ficha.reasignar(d.eleccion, d.texto)
      case 'prioridad':
        return this.ficha.priorizar(d.eleccion as Prioridad, d.texto)
      case 'resolver':
        return this.ficha.cambiarEstado('RESUELTO', d.texto)
      case 'esperar':
        return this.ficha.cambiarEstado('ESPERANDO_PERSONA', d.texto)
      case 'cerrar':
        return this.ficha.cambiarEstado('CERRADO')
      case 'NEGOCIO':
      case 'CLIENTE':
        return this.ficha.resolverReclamo(acto, d.texto)
      case 'CONFIRMAR':
      case 'RECHAZAR':
        return this.ficha.confirmarReclamo(acto, this.ficha.ticket()!.propuestaDeResolucion!.resolucion as Resolucion, d.texto, d.evidenciaMfa)
    }
  }

  constructor() {
    effect(() => {
      this.ticketId()
      untracked(() => void this.ficha.cargar())
    })
    this.avisos.novedades.pipe(takeUntilDestroyed()).subscribe((n) => {
      if (n.ticketId === this.ticketId() && n.version > this.ficha.version()) void this.ficha.refrescar()
    })
    this.avisos.conectado.pipe(takeUntilDestroyed()).subscribe(() => void this.ficha.refrescar())
    // El aviso en vivo es de quien atiende: sin ese permiso el servidor no da el boleto.
    if (this.sesion.puede('TICKET_ATENDER')) this.avisos.iniciar()
    const reloj = setInterval(() => this.ahora.set(Date.now()), MINUTO)
    inject(DestroyRef).onDestroy(() => clearInterval(reloj))
  }

  /** Lo pone en la respuesta, sin mandarlo y sin borrar lo que ya estaba escrito. */
  protected usarTexto(texto: string): void {
    this.respuesta.update((r) => (r.includes(texto) ? r : [r.trimEnd(), texto].filter(Boolean).join('\n\n')))
  }

  protected readonly retomar = () => this.ficha.cambiarEstado('EN_ATENCION')

  protected usarRespuesta(texto: string): void {
    const junto = [this.respuesta().trim(), texto].filter(Boolean).join('\n\n')
    const entra = junto.length <= TEXTO_MAXIMO
    this.fallo.set(entra ? null : textosDeSoporte.respuestas.noEntra)
    if (entra) this.respuesta.set(junto)
  }

  protected abrir(acto: Acto): void {
    this.fallo.set(null)
    this.dialogo()?.abrir(acto)
  }

  /** Lo que no necesita diálogo: tomar, retomar, traer lo anterior, abrir una foto. Uno por vez y con su error a la vista. */
  protected async hacer(que: string, acto: () => Promise<unknown>): Promise<void> {
    if (this.ocupado()) return
    this.ocupado.set(que)
    this.fallo.set(null)
    try {
      await acto()
    } catch (e) {
      this.fallo.set(traducir(e).mensaje)
    } finally {
      this.ocupado.set(null)
    }
  }

  /** La pestaña se abre en el clic (después el navegador la bloquearía) y sin acceso a esta ventana. */
  protected verFoto(adjuntoId: string): void {
    const pestana = window.open('', '_blank')
    if (pestana) pestana.opener = null
    void this.hacer('foto', async () => {
      try {
        const url = URL.createObjectURL(await this.ficha.foto(adjuntoId))
        if (pestana) pestana.location.href = url
        // La pestaña ya la leyó: no se deja la foto de una persona en memoria hasta cerrar el backoffice.
        setTimeout(() => URL.revokeObjectURL(url), MINUTO)
      } catch (e) {
        pestana?.close()
        throw e
      }
    })
  }
}
