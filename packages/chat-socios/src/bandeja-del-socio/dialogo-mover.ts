import { ChangeDetectionStrategy, Component, computed, effect, input, model, output, signal, untracked } from '@angular/core'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ListaDeOpciones, type Opcion } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import type { Carpeta } from '../dominio/modelo'

export const SIN_CARPETA = 'SIN_CARPETA'

/**
 * «Mover a…» (CU-155): elegir la carpeta destino con un `<select>` nativo dentro del diálogo de la
 * casa. Sin arrastrar: teclado, lector y táctil hacen lo mismo. Emite el `carpetaId` o `null`
 * (sacar de su carpeta).
 */
@Component({
  selector: 'ap-chat-dialogo-mover',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Dialogo, ListaDeOpciones],
  template: `
    <ap-dialogo
      [titulo]="'Mover la conversación con ' + nombreCliente()"
      textoDeConfirmar="Mover"
      [cargando]="cargando()"
      [confirmarDeshabilitado]="sinCambios() || cargando()"
      [(abierto)]="abierto"
      (confirmar)="enviar()"
    >
      <ap-lista-de-opciones etiqueta="Carpeta destino" [opciones]="opciones()" [valor]="destino()" (valorChange)="destino.set($event)" [error]="error()" ayuda="La conversación se ve igual en «Todas»." />
    </ap-dialogo>
  `,
})
export class DialogoMover {
  readonly abierto = model(false)
  readonly nombreCliente = input.required<string>()
  readonly carpetas = input.required<readonly Carpeta[]>()
  readonly carpetaActual = input<string | undefined>()
  readonly cargando = input(false)
  readonly error = input<string>()
  readonly mover = output<string | null>()

  protected readonly destino = signal(SIN_CARPETA)
  protected readonly opciones = computed<Opcion[]>(() => [{ valor: SIN_CARPETA, texto: 'Sin carpeta' }, ...this.carpetas().map((c) => ({ valor: c.carpetaId, texto: c.nombre }))])
  protected readonly sinCambios = computed(() => this.destino() === (this.carpetaActual() ?? SIN_CARPETA))

  constructor() {
    effect(() => {
      if (this.abierto()) untracked(() => this.destino.set(this.carpetaActual() ?? SIN_CARPETA))
    })
  }

  protected enviar(): void {
    if (this.sinCambios() || this.cargando()) return
    const d = this.destino()
    this.mover.emit(d === SIN_CARPETA ? null : d)
  }
}
