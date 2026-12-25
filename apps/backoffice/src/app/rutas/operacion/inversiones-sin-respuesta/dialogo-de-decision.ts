import { ChangeDetectionStrategy, Component, computed, input, linkedSignal, model, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { Monto } from '@aportaya/ui/monto/monto'
import type { OrdenSinRespuesta } from './dominio/cu122-sin-respuesta'
import { textosSinRespuesta } from './textos'

/** Autorizar el cierre que pidió otra persona, o descartarlo con su motivo. Muestra todo lo que se va a firmar. */
@Component({
  selector: 'ap-dialogo-de-decision',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Dialogo, Monto],
  template: `
    <ap-dialogo [titulo]="textos().titulo" [textoDeConfirmar]="cargando() ? textos().enviando : textos().accion" [textoDeCancelar]="t.cancelar" [cargando]="cargando()" [confirmarDeshabilitado]="cargando()" [(abierto)]="abierto" (confirmar)="enviar()" (cancelar)="cancelar.emit()">
      @if (orden(); as o) {
        @if (o.cierre; as c) {
          <div class="cuerpo">
            <dl>
              <dt>{{ t.detalle.orden }}</dt><dd class="id">{{ o.ordenId }}</dd>
              <dt>{{ t.detalle.producto }}</dt><dd>{{ o.productoCodigo }}</dd>
              <dt>{{ t.detalle.monto }}</dt><dd><ap-monto [monto]="o.monto.monto" [moneda]="o.monto.moneda" /></dd>
              <dt>{{ t.dialogoPedir.desenlace }}</dt><dd>{{ t.desenlaces[c.desenlace] }}</dd>
              <dt>{{ t.dialogoPedir.comprobante }}</dt><dd>{{ c.comprobante }}</dd>
            </dl>
            <p>{{ t.pedidoPor(c.motivo) }}</p>
            @if (error()) { <ap-alerta tono="error" role="alert">{{ error() }}</ap-alerta> }
            @if (descarta()) {
              <p>{{ t.dialogoDescartar.descripcion }}</p>
              <ap-area-de-texto [etiqueta]="t.dialogoDescartar.etiqueta" [ayuda]="t.dialogoPedir.ayudaMotivo" [maximo]="300" [error]="corto()" [deshabilitado]="cargando()" [(valor)]="motivo" />
            } @else {
              <p>{{ t.dialogoAutorizar.efecto[c.desenlace] }}</p>
              <p>{{ t.dialogoAutorizar.aviso }}</p>
            }
          </div>
        }
      }
    </ap-dialogo>
  `,
  styles: `
    .cuerpo { display: grid; gap: var(--s4); }
    p { margin: 0; overflow-wrap: anywhere; }
    dl { display: grid; grid-template-columns: minmax(0, 2fr) minmax(0, 3fr); gap: var(--s1) var(--s3); margin: 0; }
    dt { color: var(--text-2); }
    dd { margin: 0; overflow-wrap: anywhere; }
    .id { font-family: var(--mono); font-size: .92em; }
  `,
})
export class DialogoDeDecision {
  protected readonly t = textosSinRespuesta
  readonly orden = input<OrdenSinRespuesta | null>(null)
  readonly descarta = input(false)
  readonly cargando = input(false)
  readonly error = input('')
  readonly abierto = model(false)
  /** El motivo del descarte; vacío al autorizar. */
  readonly confirmar = output<string>()
  readonly cancelar = output<void>()
  protected readonly motivo = linkedSignal({ source: this.abierto, computation: () => '' })
  private readonly intento = linkedSignal({ source: this.abierto, computation: () => false })
  protected readonly textos = computed(() => (this.descarta() ? this.t.dialogoDescartar : this.t.dialogoAutorizar))
  protected readonly corto = computed(() => (this.intento() && this.motivo().trim().length < 20 ? this.t.falta.motivo : ''))

  protected enviar(): void {
    this.intento.set(true)
    if (this.cargando() || (this.descarta() && this.corto())) return
    this.confirmar.emit(this.descarta() ? this.motivo().trim() : '')
  }
}
