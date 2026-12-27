import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core'
import { Router, RouterLink } from '@angular/router'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Paginacion } from '@aportaya/ui/paginacion/paginacion'
import type { PaginaDeTableros, Tablero } from 'clientes/angular/auditoria'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { AREAS } from './armado'
import { recursoMisTableros, TABLEROS_POR_PAGINA } from '../dominio/tableros-propios'
import { textosPropios } from './textos'

/** CU-240 · los tableros que armó la persona y los que se comparten con su área. */
@Component({
  selector: 'ap-mis-tableros',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CabeceraDePagina, ChipEstado, EstadoDePantalla, Paginacion, RouterLink],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Tableros" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <ap-boton class="nuevo" variante="primario" icono="mas" (pulsado)="armar()">{{ t.nuevo }}</ap-boton>
      <a class="metas" routerLink="/tablero/metas">Metas y avisos</a>
      <ap-estado-de-pantalla
        [recurso]="tableros"
        [vacio]="ninguno"
        [mensajeVacio]="t.vacio"
        [explicacionVacio]="t.explicacionVacio"
        [etiquetaDeCarga]="t.cargando"
        (reintentar)="tableros.reload()"
      >
        @if (tableros.hasValue()) {
          <ul>
            @for (b of tableros.value().items; track b.id) {
              <li>
                <a [routerLink]="['/tablero/mios', b.id]">{{ b.nombre }}</a>
                <p>{{ t.indicadores(b.tarjetas.length) }}</p>
                <ap-chip-estado tono="neutro">{{ conQuien(b) }}</ap-chip-estado>
              </li>
            }
          </ul>
          @if (tableros.value().total > porPagina) {
            <ap-paginacion [etiqueta]="t.paginacion" [(pagina)]="pagina" [totalDeFilas]="tableros.value().total" [porPagina]="porPagina" nombreDeRegistros="tableros" />
          }
        }
      </ap-estado-de-pantalla>
    </section>
  `,
  styles: `
    .pantalla { display: grid; gap: var(--s5); }
    .pantalla > * { min-width: 0; }
    .nuevo { justify-self: start; }
    a.metas { justify-self: start; display: inline-flex; align-items: center; min-height: var(--area-tactil); color: var(--text); font-weight: 600; text-decoration: underline; }
    a.metas::after { content: none; }
    a.metas:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    ul { list-style: none; margin: 0 0 var(--s4); padding: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, 16rem), 1fr)); gap: var(--s4); }
    li { position: relative; display: grid; gap: var(--s2); justify-items: start; align-content: start; padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    li:hover { border-color: var(--brand); }
    a { color: var(--text); font-weight: 600; text-decoration: none; overflow-wrap: anywhere; }
    /* Toda la tarjeta abre el tablero; para el teclado y el lector sigue siendo un solo enlace. */
    a::after { content: ''; position: absolute; inset: 0; border-radius: var(--r-lg); }
    a:focus-visible { outline: none; }
    a:focus-visible::after { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    p { margin: 0; color: var(--text-2); }
  `,
})
export class MisTableros {
  protected readonly t = textosPropios.mios
  protected readonly porPagina = TABLEROS_POR_PAGINA
  protected readonly pagina = signal(1)
  protected readonly tableros = recursoMisTableros(this.pagina)
  protected readonly ninguno = (p: PaginaDeTableros) => p.total === 0
  private readonly router = inject(Router)

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }

  protected conQuien(b: Tablero): string {
    if (!b.propio) return this.t.compartido
    return b.areas.length ? b.areas.map((a) => AREAS[a]).join(' · ') : this.t.privado
  }

  protected armar(): void {
    void this.router.navigateByUrl('/tablero/mios/nuevo')
  }
}
