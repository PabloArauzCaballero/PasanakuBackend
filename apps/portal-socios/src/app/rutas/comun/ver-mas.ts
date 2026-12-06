import { ChangeDetectionStrategy, Component, input, output } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'

/**
 * «Ver más …» al pie de una lista por cursor: solo aparece si el servidor dice que hay más (`proximoCursor`), se
 * bloquea mientras pide, y si la página siguiente falla lo dice al lado, sin borrar lo que ya se ve (R0-637 H2).
 */
@Component({
  selector: 'ap-ver-mas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton],
  template: `
    @if (hayMas()) {
      <ap-boton variante="secundario" icono="recarga" [cargando]="cargando()" [deshabilitado]="cargando()" (pulsado)="pedir.emit()">{{ cargando() ? 'Cargando…' : texto() }}</ap-boton>
    }
    @if (error(); as e) { <p class="error" role="alert">{{ e }} Lo que ya ves sigue acá.</p> }
  `,
  styles: `
    :host { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s3); padding-top: var(--s3); }
    .error { margin: 0; font: var(--t-cuerpo-chico); color: var(--err-texto); }
  `,
})
export class VerMas {
  readonly hayMas = input.required<boolean>()
  readonly cargando = input(false)
  readonly error = input<string | null>(null)
  readonly texto = input('Ver más')
  readonly pedir = output<void>()
}
