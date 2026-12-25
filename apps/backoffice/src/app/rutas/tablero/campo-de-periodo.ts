import { ChangeDetectionStrategy, Component, input, output } from '@angular/core'
import type { Granularidad } from './dominio/indicadores'
import { textosTablero } from './textos'

/** El día, el mes o el año que mira un tablero. Lo comparten los tableros por rol y los que arma cada persona. */
@Component({
  selector: 'ap-campo-de-periodo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <label for="tablero-periodo">{{ t.campo[granularidad()] }}</label>
    @switch (granularidad()) {
      @case ('dia') { <input id="tablero-periodo" type="date" [value]="valor()" [max]="maximo()" (change)="elegir($event)" /> }
      @case ('mes') { <input id="tablero-periodo" type="month" [value]="valor()" [max]="maximo()" (change)="elegir($event)" /> }
      @case ('anio') { <input id="tablero-periodo" type="number" inputmode="numeric" [value]="valor()" [max]="maximo()" (change)="elegir($event)" /> }
    }
  `,
  styles: `
    :host { display: grid; gap: var(--s1); font-weight: 600; color: var(--text-2); }
    input { min-height: var(--area-tactil); padding: 0 var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-sm); background: var(--surface); color: var(--text); font: inherit; }
    input:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class CampoDePeriodo {
  protected readonly t = textosTablero.porRol
  readonly granularidad = input.required<Granularidad>()
  readonly valor = input.required<string>()
  readonly maximo = input.required<string>()
  readonly elegido = output<string>()

  /** Vaciar el campo no es elegir: queda el que estaba. */
  protected elegir(e: Event): void {
    const valor = (e.target as HTMLInputElement).value
    if (valor) this.elegido.emit(valor)
  }
}
