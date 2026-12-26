import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import type { IndicadorDisponible } from 'clientes/angular/auditoria'
import { grupoDe, nombreDe, TARJETAS_POR_TABLERO } from './armado'
import { textosPropios } from './textos'

/** Los indicadores que la persona puede agregar, por grupo y con su fórmula en palabras. Los que ya eligió no se repiten. */
@Component({
  selector: 'ap-lista-de-disponibles',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton],
  template: `
    <section aria-labelledby="armador-disponibles">
      <h2 id="armador-disponibles" tabindex="-1">{{ t.disponibles }}</h2>
      @if (lleno()) { <p role="status">{{ t.lleno(maximo) }}</p> }
      @for (g of grupos(); track g.nombre) {
        <h3>{{ g.nombre }}</h3>
        <ul>
          @for (i of g.indicadores; track i.codigo) {
            <li [attr.data-indicador]="i.codigo">
              <div>
                <strong>{{ i.nombre }}</strong>
                <details><summary>Cómo se calcula<span class="oculto"> {{ i.nombre }}</span></summary><p>{{ i.formula }}</p></details>
              </div>
              <ap-boton data-accion="agregar" tamano="sm" icono="mas" [deshabilitado]="lleno()" (pulsado)="agregar.emit(i.codigo)">{{ t.agregar }}<span class="oculto"> {{ i.nombre }}</span></ap-boton>
            </li>
          }
        </ul>
      }
    </section>
  `,
  styles: `
    section { display: grid; gap: var(--s3); }
    h2, h3, p { margin: 0; }
    h2 { font-size: 1.15em; }
    h2:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    h3 { font-size: 1em; color: var(--text-2); }
    ul { list-style: none; margin: 0; padding: 0; }
    li { display: flex; align-items: center; justify-content: space-between; gap: var(--s3); padding: var(--s2) 0; border-bottom: var(--borde-fino) solid var(--border); }
    li > div { min-width: 0; }
    ap-boton { flex: none; }
    summary { display: flex; align-items: center; min-height: var(--area-tactil); color: var(--text-2); cursor: pointer; text-decoration: underline; }
    summary:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    details p { color: var(--text-2); overflow-wrap: anywhere; }
    .oculto { position: absolute; width: var(--borde-fino); height: var(--borde-fino); overflow: hidden; clip-path: inset(50%); }
  `,
})
export class ListaDeDisponibles {
  protected readonly t = textosPropios.armar
  protected readonly maximo = TARJETAS_POR_TABLERO
  readonly indicadores = input.required<readonly IndicadorDisponible[]>()
  readonly elegidos = input.required<ReadonlySet<string>>()
  readonly lleno = input(false)
  readonly agregar = output<string>()

  protected readonly grupos = computed(() => {
    const libres = this.indicadores()
      .filter((i) => !this.elegidos().has(i.codigo))
      .map((i) => ({ codigo: i.codigo, formula: i.formula, nombre: nombreDe(i.codigo), grupo: grupoDe(i.codigo) }))
    const nombres = [...new Set(libres.map((i) => i.grupo))].sort((a, b) => a.localeCompare(b, 'es'))
    return nombres.map((nombre) => ({ nombre, indicadores: libres.filter((i) => i.grupo === nombre) }))
  })
}
