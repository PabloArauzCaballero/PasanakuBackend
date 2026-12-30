import { ChangeDetectionStrategy, Component, input, model } from '@angular/core'

/** Casilla nativa vestida: el `input` real queda, así el teclado y el lector la ven. */
@Component({
  selector: 'ap-casilla',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <label>
      <input type="checkbox" [checked]="marcada()" [disabled]="deshabilitada()" (change)="marcada.set(entrada($event))" />
      <span class="caja" aria-hidden="true"></span>
      <span class="texto"><ng-content /></span>
    </label>
  `,
  styles: `
    label { display: inline-flex; align-items: center; gap: var(--s3); min-height: var(--area-tactil); cursor: pointer; color: var(--text); }
    input { position: absolute; width: var(--borde-fino); height: var(--borde-fino); opacity: 0; }
    .caja { width: var(--s5); height: var(--s5); flex: none; border: var(--borde-desfase) solid var(--borde-control); border-radius: var(--r-sm); background: var(--field); display: grid; place-items: center; }
    input:checked + .caja { background: var(--verde-solido); border-color: var(--verde-solido); }
    /* Un tilde, no una raya: la raya se lee como «a medias». */
    input:checked + .caja::after { content: ''; width: 30%; height: 60%; margin-bottom: 15%; border: solid var(--sobre-verde-solido); border-width: 0 var(--borde-desfase) var(--borde-desfase) 0; transform: rotate(45deg); }
    input:focus-visible + .caja { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    input:disabled ~ * { opacity: .5; }
  `,
})
export class Casilla {
  readonly marcada = model(false)
  readonly deshabilitada = input(false)
  entrada(e: Event): boolean {
    return (e.target as HTMLInputElement).checked
  }
}
