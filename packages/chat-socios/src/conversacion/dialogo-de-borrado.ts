import { ChangeDetectionStrategy, Component, computed, effect, input, model, output, signal, untracked } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { GrupoRadio, type OpcionDeRadio } from '@aportaya/ui/grupo-radio/grupo-radio'

export type AlcanceDeBorrado = 'PARA_MI' | 'PARA_TODOS'

/**
 * Borrar un mensaje (CU-157). «Para todos» solo se ofrece en un mensaje propio; la ventana de una
 * hora la decide el servidor (AP-CU157-01) y su error queda en el diálogo, sin cerrarlo.
 */
@Component({
  selector: 'ap-chat-dialogo-de-borrado',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Dialogo, GrupoRadio],
  template: `
    <ap-dialogo titulo="Borrar el mensaje" textoDeConfirmar="Borrar" [destructivo]="true" [cargando]="cargando()" [confirmarDeshabilitado]="cargando()" [(abierto)]="abierto" (confirmar)="enviar()">
      <ap-grupo-radio etiqueta="¿Para quién se borra?" [opciones]="opciones()" [(elegido)]="alcance" />
      @if (error()) { <ap-alerta tono="error">{{ error() }}</ap-alerta> }
    </ap-dialogo>
  `,
})
export class DialogoDeBorrado {
  readonly abierto = model(false)
  readonly esMio = input(false)
  readonly cargando = input(false)
  readonly error = input<string>()
  readonly borrar = output<AlcanceDeBorrado>()

  protected readonly alcance = signal<string | null>('PARA_MI')
  protected readonly opciones = computed<OpcionDeRadio[]>(() => [
    { valor: 'PARA_MI', texto: 'Solo para mí', detalle: 'Deja de verse en tu bandeja. El cliente lo sigue viendo.' },
    ...(this.esMio() ? [{ valor: 'PARA_TODOS', texto: 'Para todos', detalle: 'Nadie ve el contenido; queda «mensaje borrado». Solo dentro de la primera hora.' }] : []),
  ])

  constructor() {
    effect(() => {
      if (this.abierto()) untracked(() => this.alcance.set('PARA_MI'))
    })
  }

  protected enviar(): void {
    if (this.cargando()) return
    this.borrar.emit(this.alcance() === 'PARA_TODOS' ? 'PARA_TODOS' : 'PARA_MI')
  }
}
