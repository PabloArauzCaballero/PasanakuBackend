import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core'
import { DOCUMENT } from '@angular/common'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { clavesDe, TONO_DE_DIFERENCIA } from './dominio/para-mirar-primero'
import { textoDelValor, type Tarjeta } from './dominio/indicadores'
import { textosTablero } from './textos'

/**
 * Lo que no cierra, antes que todo lo demás: entre veinte tarjetas, un faltante no se puede encontrar de casualidad. Cada
 * renglón lleva a su tarjeta. Si no hay nada que mirar, no ocupa lugar.
 */
@Component({
  selector: 'ap-para-mirar-primero',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChipEstado],
  template: `
    @if (claves().length) {
      <section aria-labelledby="para-mirar-primero">
        <h2 id="para-mirar-primero">{{ t.titulo }}</h2>
        <ul>
          @for (k of claves(); track k.codigo + (k.moneda ?? '')) {
            <li>
              <button type="button" (click)="ir(k)">
                <ap-chip-estado [tono]="TONO[k.diferencia!]">{{ textos.diferencia[k.diferencia!].titulo }}</ap-chip-estado>
                <span class="nombre">{{ k.nombre }}</span>
                <span class="cifra">{{ k.moneda ? enTexto(k) : k.texto }}</span>
              </button>
            </li>
          }
        </ul>
      </section>
    }
  `,
  styles: `
    section { display: grid; gap: var(--s2); padding: var(--s4); border: var(--borde-fino) solid var(--borde-control); border-radius: var(--r-lg); background: var(--surface); }
    h2 { margin: 0; font-size: 1.15em; color: var(--text); }
    ul { list-style: none; margin: 0; padding: 0; }
    li + li { border-top: var(--borde-fino) solid var(--border); }
    button { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s1) var(--s3); width: 100%; min-height: var(--area-tactil); padding: var(--s2) 0; border: 0; background: transparent; color: var(--text); font: inherit; text-align: start; cursor: pointer; }
    button:hover .nombre { text-decoration: underline; }
    button:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); border-radius: var(--r-sm); }
    .cifra { margin-inline-start: auto; font-weight: 600; font-variant-numeric: tabular-nums; }
  `,
})
export class ParaMirarPrimero {
  protected readonly textos = textosTablero.porRol
  protected readonly t = textosTablero.porRol.mirarPrimero
  protected readonly TONO = TONO_DE_DIFERENCIA
  readonly tarjetas = input.required<readonly Tarjeta[]>()
  protected readonly claves = computed(() => clavesDe(this.tarjetas()))
  private readonly documento = inject(DOCUMENT)

  protected enTexto(k: Tarjeta): string {
    return textoDelValor(k.valor!, k.moneda!)
  }

  /** El foco viaja con la vista: quien usa teclado o lector llega al mismo lugar. */
  protected ir(k: Tarjeta): void {
    const tarjeta = this.documento.getElementById(idDeTarjeta(k))
    tarjeta?.focus({ preventScroll: true })
    tarjeta?.scrollIntoView?.({ block: 'center' })
  }
}

/** El mismo indicador puede estar en dos monedas. */
export function idDeTarjeta(k: Tarjeta): string {
  return `indicador-${k.codigo}${k.moneda ? `-${k.moneda}` : ''}`
}
