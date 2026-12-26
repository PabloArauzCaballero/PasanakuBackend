import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import type { Clase } from './dominio/pendientes'
import { SeccionDePendientes } from './seccion-de-pendientes'
import { textosPorAutorizar } from './textos'

/** CU-14 · CU-19 · CU-33 — lo que espera una segunda firma, en un solo lugar. Exige REVERSO_AUTORIZAR y el servidor decide. */
@Component({
  selector: 'ap-pantalla-por-autorizar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, SeccionDePendientes],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <div class="clases">@for (c of clases; track c) { <ap-seccion-de-pendientes [clase]="c" /> }</div>
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    .clases { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s6); }
    @media (min-width: 80rem) { .clases { grid-template-columns: repeat(3, minmax(0, 1fr)); gap: var(--s4); } }
  `,
})
export class PantallaPorAutorizar {
  protected readonly t = textosPorAutorizar
  protected readonly clases: readonly Clase[] = ['reversos', 'comisiones', 'reembolsos']
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }
}
