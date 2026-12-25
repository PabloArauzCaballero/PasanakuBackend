import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import type { Medida } from '../dominio/cu180-avisos'
import { porcentajeDeToques, valorDeMedida } from './textos-de-avisos'

/**
 * CU-182 · los números de un aviso, **cada uno con su definición a la vista**. Lo que nadie mide dice «Sin medición»:
 * nunca un cero, que sería afirmar algo. El porcentaje de toques se calcula sobre los aceptados y lo dice.
 */
@Component({
  selector: 'ap-resultados-de-aviso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dl>
      @for (m of medidas(); track m.codigo) {
        <div>
          <dt>{{ m.nombre }}</dt>
          <dd class="valor" [class.sin]="m.valor === undefined || m.valor === null">{{ valor(m) }}</dd>
          <dd>{{ m.definicion }}@if (m.codigo === 'TOCADOS' && porcentaje(); as p) { <strong>&nbsp;{{ p }}</strong> }</dd>
        </div>
      }
    </dl>
  `,
  styles: `
    dl { display: grid; gap: var(--s3); grid-template-columns: repeat(auto-fit, minmax(min(100%, 14rem), 1fr)); margin: 0; }
    div { display: grid; align-content: start; gap: var(--s1); padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface); }
    dt { font-weight: 600; color: var(--text); }
    dd { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
    .valor { font: var(--t-cifra); color: var(--text); font-variant-numeric: tabular-nums; }
    .sin { font: var(--t-cuerpo-fuerte); color: var(--text-2); }
  `,
})
export class ResultadosDeAviso {
  readonly medidas = input.required<readonly Medida[]>()
  protected readonly valor = (m: Medida) => valorDeMedida(m.valor)
  protected readonly porcentaje = computed(() => {
    const de = (codigo: Medida['codigo']) => this.medidas().find((m) => m.codigo === codigo)?.valor
    return porcentajeDeToques(de('TOCADOS'), de('ACEPTADOS'))
  })
}
