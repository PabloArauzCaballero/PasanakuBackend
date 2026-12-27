import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Paginacion } from '@aportaya/ui/paginacion/paginacion'
import type { PaginasPorNumero } from './paginas-por-numero'

/** Los estados de un listado del libro alrededor de su tabla (que entra por proyección) y su paginación. */
@Component({
  selector: 'ap-estados-de-paginas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Esqueleto, EstadoDeError, EstadoVacio, Paginacion],
  template: `
    @switch (paginas().estado()) {
      @case ('cargando') { <ap-esqueleto [lineas]="6" [etiqueta]="textoCargando()" /> }
      @case ('denegado') { <ap-estado-vacio motivo="porPermiso" titulo="No tenés acceso a esto." [explicacion]="textoDenegado()" /> }
      @case ('error') { <ap-estado-de-error [titulo]="textoError()" [mensaje]="paginas().error()?.mensaje" [trazaId]="paginas().error()?.trazaId" (reintentar)="paginas().recargar()" /> }
      @default {
        @if (paginas().filas().length > 0) { <ng-content /> }
        @else if (paginas().pagina() > 1) { <ap-estado-vacio titulo="Esta página ya no trae registros." explicacion="Volvé a la página anterior." /> }
        @else { <ng-content select="[vacio]" /> }
      }
    }
    @if (conPaginacion()) {
      <ap-paginacion [etiqueta]="'Paginación de ' + titulo()" [pagina]="paginas().pagina()" (paginaChange)="paginas().irAPagina($event)" [totalDeFilas]="paginas().total()" [porPagina]="paginas().porPagina()" (porPaginaChange)="paginas().cambiarPorPagina($event)" [opcionesPorPagina]="opciones" [conRegistros]="false" />
    }
  `,
  styles: `:host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }`,
})
export class EstadosDePaginas {
  readonly titulo = input.required<string>()
  readonly paginas = input.required<PaginasPorNumero<unknown>>()
  readonly textoCargando = input.required<string>()
  readonly textoError = input.required<string>()
  readonly textoDenegado = input<string>()
  protected readonly opciones = [10, 25, 50, 100] as const
  protected readonly conPaginacion = computed(() => this.paginas().estado() === 'lista' && (this.paginas().pagina() > 1 || this.paginas().filas().length > 0))
}
