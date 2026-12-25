import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core'
import { RouterLink } from '@angular/router'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { textosDelLibro } from '../textos-del-libro'
import { ListadoDeDevoluciones } from './listado-de-devoluciones'
import { textosDevoluciones } from './textos'

/** CU-14 y CU-19 · todo lo que se pidió devolver y en qué quedó. Autorizar es de otra pantalla y de otro cargo. */
@Component({
  selector: 'ap-pantalla-de-devoluciones',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, ListadoDeDevoluciones, RouterLink],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina [eyebrow]="seccion" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <p class="barra">
        @if (puedePedir()) { <span>{{ t.comoPedir }}</span> }
        <a class="enlace" routerLink="/contabilidad/asientos">{{ t.irAlLibro }}</a>
        @if (puedeAutorizar()) { <a class="enlace" routerLink="/operacion/por-autorizar">{{ t.irAAutorizar }}</a> }
      </p>
      <ap-listado-de-devoluciones clase="reversos" />
      <ap-listado-de-devoluciones clase="reembolsos" />
    </section>
  `,
  styleUrl: '../asientos/enlace.css',
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s6); min-width: 0; }
    .barra { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s4); margin: 0; }
  `,
})
export class PantallaDeDevoluciones {
  protected readonly seccion = textosDelLibro.seccion
  protected readonly t = textosDevoluciones
  private readonly sesion = inject(Sesion)
  protected readonly puedePedir = computed(() => this.sesion.puede('REVERSO_SOLICITAR') || this.sesion.puede('REVERSO_AUTORIZAR'))
  protected readonly puedeAutorizar = computed(() => this.sesion.puede('ver:operacion') && this.sesion.puede('REVERSO_AUTORIZAR'))

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }
}
