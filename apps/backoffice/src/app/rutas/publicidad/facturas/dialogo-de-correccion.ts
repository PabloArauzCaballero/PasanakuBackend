import { ChangeDetectionStrategy, Component, computed, input, model, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { accionesDeCorreccion, rechazoDeCorreccion, type FilaDeFactura, type Rechazo } from '../dominio/cu114-facturas'

export type PedidoDeCorreccion = { factura: FilaDeFactura; accion: 'pedir' | 'aprobar' | 'rechazar' }

const textos = {
  pedir: { titulo: 'Pedir la corrección', confirmar: 'Pedir corrección', tono: 'info', que: 'Se pide una nota de crédito por el total. La factura no cambia hasta que otra persona la apruebe.' },
  aprobar: { titulo: 'Aprobar la corrección', confirmar: 'Aprobar', tono: 'aviso', que: 'La factura deja de contar como cobrada: el consumo que sí correspondía entra en la factura siguiente. No se puede deshacer.' },
  rechazar: { titulo: 'Rechazar la corrección', confirmar: 'Rechazar', tono: 'info', que: 'La factura queda como está. La nota queda registrada como rechazada.' },
} as const

/** La confirmación: qué va a pasar, el motivo y el rechazo del servidor sin perder lo escrito. */
@Component({
  selector: 'ap-dialogo-de-correccion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Dialogo, ErrorDeEnvio],
  template: `
    <ap-dialogo [titulo]="texto().titulo" [textoDeConfirmar]="enviando() ? 'Enviando…' : texto().confirmar" [cargando]="enviando()" [confirmarDeshabilitado]="!puede()" [puedeDescartar]="puedeCerrar" [abierto]="true" (confirmar)="enviar()" (cancelar)="cerrado.emit()">
      <p class="factura"><strong>{{ pedido().factura.razonSocial }}</strong> · {{ pedido().factura.periodo }} · {{ pedido().factura.importe }}</p>
      <ap-alerta [tono]="texto().tono" titulo="Qué va a pasar">{{ texto().que }}</ap-alerta>
      @if (pedido().accion === 'pedir') {
        <ap-area-de-texto etiqueta="Motivo" [(valor)]="motivo" [maximo]="500" [deshabilitado]="enviando()" ayuda="Lo lee quien la aprueba. Mínimo 10 caracteres." />
      } @else {
        <p class="factura">Motivo: {{ pedido().factura.motivo }}</p>
      }
      <ap-error-de-envio [error]="rechazo()" />
    </ap-dialogo>
  `,
  styles: `:host { display: contents; } .factura { margin: 0 0 var(--s3); overflow-wrap: anywhere; } ap-area-de-texto { display: block; margin-top: var(--s4); }`,
})
export class DialogoDeCorreccion {
  readonly pedido = input.required<PedidoDeCorreccion>()
  readonly hecho = output<PedidoDeCorreccion['accion']>()
  readonly desactualizada = output<void>()
  readonly cerrado = output<void>()

  private readonly acciones = accionesDeCorreccion()
  protected readonly motivo = model('')
  protected readonly enviando = signal(false)
  protected readonly rechazo = signal<Rechazo | null>(null)
  protected readonly texto = computed(() => textos[this.pedido().accion])
  protected readonly puede = computed(() => !this.enviando() && (this.pedido().accion !== 'pedir' || this.motivo().trim().length >= 10))
  protected readonly puedeCerrar = () => !this.enviando()

  async enviar(): Promise<void> {
    if (!this.puede()) return
    const { factura, accion } = this.pedido()
    this.enviando.set(true)
    this.rechazo.set(null)
    try {
      if (accion === 'pedir') await this.acciones.pedir(factura.id, this.motivo().trim())
      else await this.acciones.resolver(factura.notaId!, accion === 'aprobar')
      this.hecho.emit(accion)
    } catch (e) {
      const r = rechazoDeCorreccion(e)
      this.rechazo.set(r)
      if (r.releer) this.desactualizada.emit()
    } finally {
      this.enviando.set(false)
    }
  }
}
