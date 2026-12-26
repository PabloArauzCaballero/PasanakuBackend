import { ChangeDetectionStrategy, Component, computed, input, linkedSignal, model, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { textosDetenidas } from './textos'

/** Pedir (con motivo) o confirmar. El motivo vive acá mientras está abierto: un fallo no lo borra (regla 95.3.3). */
@Component({
  selector: 'ap-dialogo-de-retoma',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Dialogo],
  template: `
    <ap-dialogo [titulo]="textos().titulo" [textoDeConfirmar]="cargando() ? textos().enviando : textos().accion" [textoDeCancelar]="t.cancelar" [cargando]="cargando()" [confirmarDeshabilitado]="cargando()" [(abierto)]="abierto" (confirmar)="enviar()" (cancelar)="cancelar.emit()">
      <div class="cuerpo">
        <dl>
          <dt>{{ t.columnas.periodoId }}</dt><dd>{{ periodoId() }}</dd>
          <dt>{{ t.columnas.grupoId }}</dt><dd>{{ grupoId() }}</dd>
        </dl>
        <p>{{ descripcion() }}</p>
        @if (error()) { <ap-alerta tono="error" role="alert">{{ error() }}</ap-alerta> }
        @if (pide()) {
          <ap-area-de-texto [etiqueta]="t.dialogoPedir.etiqueta" [ayuda]="t.dialogoPedir.ayuda" [maximo]="300" [error]="errorDeCampo() || corto()" [deshabilitado]="cargando()" [(valor)]="motivo" />
        }
      </div>
    </ap-dialogo>
  `,
  styles: `
    .cuerpo { display: grid; gap: var(--s3); }
    p { margin: 0; overflow-wrap: anywhere; }
    dl { display: grid; grid-template-columns: auto minmax(0, 1fr); gap: var(--s1) var(--s3); margin: 0; }
    dt { color: var(--text-2); }
    dd { margin: 0; overflow-wrap: anywhere; font-family: var(--mono); font-size: .92em; }
  `,
})
export class DialogoDeRetoma {
  protected readonly t = textosDetenidas
  /** El motivo de quien la pidió; `null` cuando se está pidiendo. */
  readonly motivoPedido = input<string | null>(null)
  /** Cuál es: con varias filas parecidas es fácil confirmar otra. */
  readonly periodoId = input('')
  readonly grupoId = input('')
  readonly cargando = input(false)
  readonly error = input('')
  readonly errorDeCampo = input('')
  readonly abierto = model(false)
  readonly confirmar = output<string>()
  readonly cancelar = output<void>()
  /** Cada vez que se abre arranca vacío; mientras sigue abierto, un fallo no lo toca. */
  protected readonly motivo = linkedSignal({ source: this.abierto, computation: () => '' })
  private readonly intento = linkedSignal({ source: this.abierto, computation: () => false })
  protected readonly pide = computed(() => this.motivoPedido() === null)
  protected readonly textos = computed(() => (this.pide() ? this.t.dialogoPedir : this.t.dialogoConfirmar))
  protected readonly descripcion = computed(() => {
    const pedido = this.motivoPedido()
    return pedido === null ? this.t.dialogoPedir.descripcion : this.t.dialogoConfirmar.descripcion(pedido)
  })
  protected readonly corto = computed(() => (this.intento() && this.motivo().trim().length < 10 ? this.t.dialogoPedir.corto : ''))

  protected enviar(): void {
    this.intento.set(true)
    if (this.cargando() || (this.pide() && this.corto())) return
    this.confirmar.emit(this.motivo().trim())
  }
}
