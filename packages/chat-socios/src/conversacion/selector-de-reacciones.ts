import { ChangeDetectionStrategy, Component, input, output } from '@angular/core'
import { REACCIONES, type Reaccion } from '../dominio/modelo'

/**
 * Las seis reacciones del contrato (CU-154) como botones de alternar. Cada uno tiene nombre
 * accesible propio («Me gusta») y lo muestra también como tooltip nativo del sistema; la elegida
 * se marca con `aria-pressed` y con un borde, no solo con color. Volver a pulsar la propia la quita.
 */
@Component({
  selector: 'ap-chat-selector-de-reacciones',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="grupo" role="group" [attr.aria-label]="'Reaccionar al mensaje de ' + autor()">
      @for (r of reacciones; track r.valor) {
        <button type="button" [attr.aria-pressed]="actual() === r.valor" [attr.aria-label]="r.nombre" [title]="r.nombre" [disabled]="deshabilitado()" (click)="elegir.emit(actual() === r.valor ? null : r.valor)">
          <span aria-hidden="true">{{ r.simbolo }}</span>
        </button>
      }
    </div>
  `,
  styles: `
    :host { display: block; }
    .grupo { display: flex; flex-wrap: wrap; gap: var(--s1); padding: var(--s1); border: var(--borde-fino) solid var(--border); border-radius: var(--r-pill); background: var(--surface); box-shadow: var(--sombra-1); }
    button { min-width: var(--area-tactil); min-height: var(--area-tactil); border: var(--borde-fino) solid transparent; border-radius: var(--r-pill); background: transparent; font: var(--t-titulo-3); cursor: pointer; }
    button:hover:not(:disabled) { background: var(--surface-2); }
    button[aria-pressed='true'] { border-color: var(--accent); background: var(--surface-2); }
    button:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    button:disabled { cursor: not-allowed; filter: grayscale(1); }
  `,
})
export class SelectorDeReacciones {
  protected readonly reacciones = REACCIONES
  readonly actual = input<Reaccion | null>(null)
  readonly autor = input('la otra persona')
  readonly deshabilitado = input(false)
  readonly elegir = output<Reaccion | null>()
}
