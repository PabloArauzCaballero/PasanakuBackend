import { ChangeDetectionStrategy, Component, input, signal } from '@angular/core'
import { SelectorSegmentado, type Segmento } from '@aportaya/ui/selector-segmentado/selector-segmentado'

const VISTAS: Segmento[] = [{ valor: 'grafico', texto: 'Gráfico' }, { valor: 'tabla', texto: 'Tabla' }]

/**
 * La tarjeta de un gráfico del tablero: título, qué responde, y el conmutador «Gráfico / Tabla». La tabla es la
 * alternativa accesible y exacta de cada gráfico (CA de L4): la persona elige cómo leerlo. El gráfico se proyecta con
 * `[grafico]` y la tabla con `[tabla]`. No existe en `@aportaya/ui`: brecha registrada para extraerlo.
 */
@Component({
  selector: 'ap-panel-de-grafico',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [SelectorSegmentado],
  template: `
    <header>
      <div class="textos">
        <h2 [id]="id">{{ titulo() }}</h2>
        @if (descripcion()) { <p>{{ descripcion() }}</p> }
      </div>
      @if (conTabla()) { <ap-selector-segmentado [etiqueta]="'Ver ' + titulo() + ' como'" [segmentos]="vistas" [(elegido)]="vista" /> }
    </header>
    <div class="cuerpo">
      <div class="vista" [hidden]="vista() === 'tabla'"><ng-content select="[grafico]" /></div>
      <div class="vista" [hidden]="vista() !== 'tabla'"><ng-content select="[tabla]" /></div>
      <ng-content />
    </div>
  `,
  styles: `
    :host { display: grid; grid-template-rows: auto 1fr; gap: var(--s4); min-width: 0; padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); box-shadow: var(--sombra-1); }
    header { display: flex; flex-wrap: wrap; align-items: flex-start; justify-content: space-between; gap: var(--s3); }
    .textos { display: grid; gap: var(--s1); min-width: 0; }
    h2 { margin: 0; font: var(--t-titulo-3); color: var(--text); }
    p { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-3); }
    .cuerpo { display: grid; align-content: start; gap: var(--s3); min-width: 0; }
    .vista { min-width: 0; }
    .vista[hidden] { display: none; }
  `,
  host: { role: 'region', '[attr.aria-labelledby]': 'id' },
})
export class PanelDeGrafico {
  private static secuencia = 0
  protected readonly id = `ap-panel-${++PanelDeGrafico.secuencia}`
  readonly titulo = input.required<string>()
  readonly descripcion = input<string>()
  readonly conTabla = input(true)
  protected readonly vistas = VISTAS
  protected readonly vista = signal('grafico')
}
