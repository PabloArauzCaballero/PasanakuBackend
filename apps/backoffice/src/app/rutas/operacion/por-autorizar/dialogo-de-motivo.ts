import { ChangeDetectionStrategy, Component, input, linkedSignal, model, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { textosPorAutorizar as T } from './textos'

const MOTIVO_MINIMO = 20

/** El motivo de rechazar o retirar una solicitud. No llama a nadie: entrega el motivo ya validado y muestra lo que falló. */
@Component({
  selector: 'ap-dialogo-de-motivo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Dialogo],
  template: `
    <ap-dialogo [titulo]="titulo()" [textoDeConfirmar]="boton()" [destructivo]="true" [cargando]="ocupado()" [(abierto)]="abierto" (confirmar)="enviar()">
      <p>{{ explica() }}</p>
      <ap-area-de-texto [etiqueta]="etiqueta()" [ayuda]="ayuda" [maximo]="300" [(valor)]="motivo" [error]="falta() ? textoFalta : undefined" />
      @if (error(); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
    </ap-dialogo>
  `,
  styles: `p { margin: 0; margin-block-end: var(--s4); }`,
})
export class DialogoDeMotivo {
  readonly titulo = input.required<string>()
  readonly boton = input.required<string>()
  readonly etiqueta = input.required<string>()
  readonly explica = input.required<string>()
  readonly ocupado = input(false)
  readonly error = input<string>()
  readonly abierto = model(false)
  readonly confirmar = output<string>()
  protected readonly ayuda = T.rechazo.ayuda
  protected readonly textoFalta = T.rechazo.falta
  /** Se vacía al abrir y al cerrar; mientras sigue abierto (un intento que falló), lo escrito no se pierde. */
  protected readonly motivo = linkedSignal({ source: this.abierto, computation: () => '' })
  protected readonly falta = linkedSignal({ source: this.abierto, computation: () => false })

  protected enviar(): void {
    const motivo = this.motivo().trim()
    this.falta.set(motivo.length < MOTIVO_MINIMO)
    if (!this.falta()) this.confirmar.emit(motivo)
  }
}
