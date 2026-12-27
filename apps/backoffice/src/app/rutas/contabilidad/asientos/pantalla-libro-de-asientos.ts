import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core'
import { RouterLink } from '@angular/router'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { libroContable } from '../dominio/cu192-libro'
import { esDia, filtrosEnLaUrl } from '../dominio/filtros-en-la-url'
import { EstadosDePaginas } from '../listado/estados-de-paginas'
import { crearPaginasPorNumero } from '../listado/paginas-por-numero'
import { SITUACIONES, textosDelLibro, TIPOS_DE_OPERACION } from '../textos-del-libro'
import { ExportarLibro } from './exportar-libro'
import { FiltrosDelLibro } from './filtros-del-libro'
import { ReportesDelLibro } from './reportes-del-libro'
import { TablaDeAsientos } from './tabla-de-asientos'

const MAXIMO_DE_CUENTA = 20

/** CU-192 · el libro de asientos: filtros en la dirección, páginas del servidor y exportación para quien tiene el permiso. */
@Component({
  selector: 'ap-pantalla-libro-de-asientos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, EstadosDePaginas, EstadoVacio, ExportarLibro, FiltrosDelLibro, ReportesDelLibro, RouterLink, TablaDeAsientos],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina [eyebrow]="seccion" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <ap-filtros-del-libro [vigentes]="filtros.vigentes()" (aplicar)="filtros.aplicar($event)" />
      <div class="barra">
        <a class="enlace" routerLink="/contabilidad/control">{{ t.irAlControl }}</a>
        @if (puedeExportar()) { <ap-exportar-libro [filtros]="filtros.vigentes()" /> }
      </div>
      @if (puedeExportar()) { <ap-reportes-del-libro [filtros]="filtros.vigentes()" /> }
      <ap-estados-de-paginas [titulo]="t.titulo" [paginas]="paginas" [textoCargando]="t.cargando" [textoError]="t.error" [textoDenegado]="t.denegado">
        <ap-tabla-de-asientos [titulo]="t.titulo" [filas]="paginas.filas()" />
        <div vacio>
          @if (hayFiltros()) {
            <ap-estado-vacio motivo="porFiltro" [titulo]="t.sinCoincidencias" [explicacion]="t.sinCoincidenciasAyuda" [accionPropia]="quitar" (actuar)="filtros.aplicar({})" />
          } @else {
            <ap-estado-vacio [titulo]="t.vacio" [explicacion]="t.vacioAyuda" />
          }
        </div>
      </ap-estados-de-paginas>
    </section>
  `,
  styleUrl: './enlace.css',
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    .barra { display: flex; flex-wrap: wrap; align-items: flex-start; justify-content: space-between; gap: var(--s3); }
  `,
})
export class PantallaLibroDeAsientos {
  protected readonly seccion = textosDelLibro.seccion
  protected readonly t = textosDelLibro.libro
  protected readonly quitar = textosDelLibro.filtros.limpiar
  protected readonly filtros = filtrosEnLaUrl({
    desde: esDia,
    hasta: esDia,
    cuentaCodigo: (v) => v.length <= MAXIMO_DE_CUENTA,
    operacion: (v) => Object.hasOwn(TIPOS_DE_OPERACION, v),
    moneda: (v) => v === 'BOB' || v === 'USD',
    situacion: (v) => Object.hasOwn(SITUACIONES, v),
  })
  protected readonly hayFiltros = computed(() => Object.keys(this.filtros.vigentes()).length > 0)
  protected readonly paginas = crearPaginasPorNumero(libroContable().asientos, this.filtros.vigentes)
  private readonly sesion = inject(Sesion)
  protected readonly puedeExportar = computed(() => this.sesion.puede('CONTABILIDAD_ERP_REPORTES'))

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }
}
