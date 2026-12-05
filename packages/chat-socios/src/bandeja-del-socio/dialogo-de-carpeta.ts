import { ChangeDetectionStrategy, Component, computed, effect, input, model, output, signal, untracked } from '@angular/core'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { LARGO_DE_CARPETA } from './formato'

/**
 * Crear o renombrar una carpeta (CU-155). Reusa `ap-dialogo` (foco atrapado, `Escape`, foco
 * devuelto a quien lo abrió) y `ap-campo`. El error del servidor (409 `AP-CU155-01`, 422 `AP-CU155-02`)
 * llega por `error` y se muestra EN el campo; lo escrito no se pierde (regla 95.3.2 y 95.3.3).
 */
@Component({
  selector: 'ap-chat-dialogo-de-carpeta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Campo, Dialogo],
  template: `
    <ap-dialogo
      [titulo]="nombreActual() ? 'Renombrar la carpeta' : 'Nueva carpeta'"
      [textoDeConfirmar]="nombreActual() ? 'Guardar el nombre' : 'Crear la carpeta'"
      [cargando]="cargando()"
      [confirmarDeshabilitado]="!valido() || cargando()"
      [hayCambiosSinGuardar]="false"
      [(abierto)]="abierto"
      (confirmar)="enviar()"
    >
      <ap-campo
        etiqueta="Nombre de la carpeta"
        [valor]="nombre()"
        (valorChange)="cambiar($event)"
        [error]="errorVisible()"
        [ayuda]="'Hasta ' + largo + ' caracteres. Solo la ve tu equipo.'"
        autocompletar="off"
      />
    </ap-dialogo>
  `,
})
export class DialogoDeCarpeta {
  protected readonly largo = LARGO_DE_CARPETA
  readonly abierto = model(false)
  /** `undefined` crea; un nombre renombra esa carpeta. */
  readonly nombreActual = input<string>()
  readonly cargando = input(false)
  /** Mensaje del servidor ya traducido (nunca el texto crudo). */
  readonly error = input<string>()
  readonly guardar = output<string>()

  protected readonly nombre = signal('')
  private readonly tocado = signal(false)
  protected readonly limpio = computed(() => this.nombre().trim())
  protected readonly valido = computed(() => this.limpio().length >= 1 && this.limpio().length <= LARGO_DE_CARPETA)
  protected readonly errorVisible = computed(() => {
    if (this.tocado() && this.limpio().length > LARGO_DE_CARPETA) return `Usá como mucho ${LARGO_DE_CARPETA} caracteres.`
    return this.error()
  })

  constructor() {
    // Cada apertura parte del nombre actual (o vacío). Un error NO reinicia el campo: lo escrito queda.
    effect(() => {
      if (this.abierto())
        untracked(() => {
          this.nombre.set(this.nombreActual() ?? '')
          this.tocado.set(false)
        })
    })
  }

  protected cambiar(valor: string): void {
    this.nombre.set(valor)
    this.tocado.set(true)
  }

  protected enviar(): void {
    if (this.valido() && !this.cargando()) this.guardar.emit(this.limpio())
  }
}
