import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio, type ErrorParaVista } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Monto } from '@aportaya/ui/monto/monto'
import { errorLeido } from '../../contabilidad/listado/paginas-por-numero'
import { partidasAAclararDe, type Acto, type PartidaAAclarar } from './dominio/cu29-partidas-a-aclarar'
import { textosPartidas } from './textos'

/** CU-29 · cualquiera de las dos firmas. Muestra importe y destino antes de firmar. */
@Component({
  selector: 'ap-dialogo-firmar-partida',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Dialogo, ErrorDeEnvio, Monto],
  template: `
    <ap-dialogo [titulo]="t.acciones[acto()]" [textoDeConfirmar]="enviando() ? 'Enviando…' : t.confirmar[acto()]" [cargando]="enviando()" [puedeDescartar]="sePuedeCerrar" [confirmarDeshabilitado]="!puede()" [hayCambiosSinGuardar]="!!motivo().trim() && !enviando()" [abierto]="true" (confirmar)="enviar()" (cancelar)="cerrar.emit()">
      <dl>
        <dt>Importe</dt><dd><ap-monto [monto]="partida().monto" [moneda]="partida().moneda" /></dd>
        <dt>Destino</dt><dd>{{ t.destino }}</dd>
        <dt>Origen</dt><dd>{{ t.origenes[partida().origen] ?? partida().origen }}</dd>
        <dt>Grupo</dt><dd><code>{{ partida().grupoId }}</code></dd>
      </dl>
      <ap-alerta [tono]="acto() === 'autorizar' ? 'aviso' : 'info'">{{ t.consecuencia[acto()] }}</ap-alerta>
      <ap-area-de-texto [etiqueta]="t.motivo" [(valor)]="motivo" [maximo]="200" [deshabilitado]="enviando()" [ayuda]="t.ayudaDelMotivo" [error]="errorDelMotivo()" />
      <ap-error-de-envio [error]="error()" />
    </ap-dialogo>
  `,
  styles: `dl { display: grid; grid-template-columns: auto minmax(0, 1fr); gap: var(--s2) var(--s4); margin: 0 0 var(--s4); } dt { color: var(--text-2); } dd { margin: 0; overflow-wrap: anywhere; } code { font-family: var(--mono); font-size: .92em; } ap-area-de-texto { display: block; margin-top: var(--s4); }`,
})
export class DialogoFirmarPartida {
  readonly partida = input.required<PartidaAAclarar>()
  readonly acto = input.required<Acto>()
  readonly cerrar = output<void>()
  readonly firmada = output<void>()
  private readonly servicio = partidasAAclararDe()
  protected readonly t = textosPartidas
  protected readonly motivo = signal('')
  protected readonly enviando = signal(false)
  protected readonly errorDelMotivo = signal<string | undefined>(undefined)
  protected readonly error = signal<ErrorParaVista | null>(null)
  /** Con la firma en camino no se cierra: la persona no sabría si la plata se movió. */
  protected readonly sePuedeCerrar = () => !this.enviando()
  protected readonly puede = computed(() => !this.enviando() && this.motivo().trim().length > 0)

  protected async enviar(): Promise<void> {
    if (!this.puede()) return
    const acto = this.acto()
    this.enviando.set(true)
    this.error.set(null)
    this.errorDelMotivo.set(undefined)
    try {
      await this.servicio[acto](this.partida().partidaId, this.motivo().trim())
      this.firmada.emit()
    } catch (e) {
      const leido = errorLeido(e)
      // El único dato que manda la persona es el motivo: un 400 es de ese campo.
      if (leido.estado === 400) this.errorDelMotivo.set(this.t.motivoRechazado)
      else this.error.set(leido.codigo === 'AP-CU29-08' ? { ...leido, mensaje: this.t.rechazo[acto] } : leido)
      this.enviando.set(false)
    }
  }
}
