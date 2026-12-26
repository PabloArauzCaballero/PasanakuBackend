import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core'
import { RouterLink } from '@angular/router'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { Monto } from '@aportaya/ui/monto/monto'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { libroContable, type Filtros, type MovimientoContable } from '../dominio/cu192-libro'
import { EstadosDePaginas } from '../listado/estados-de-paginas'
import { opcionesDe } from '../listado/listado-por-cursor'
import { crearPaginasPorNumero } from '../listado/paginas-por-numero'
import { nombreDelTipo, SITUACION_CONTABLE, textosDelLibro } from '../textos-del-libro'

const T = textosDelLibro.control.porRevisar
const COLUMNAS: Columna<MovimientoContable>[] = [
  { clave: 'tipo', titulo: T.columnas.tipo },
  { clave: 'ocurridoEn', titulo: T.columnas.ocurridoEn },
  { clave: 'importe', titulo: T.columnas.importe, numerica: true },
  { clave: 'situacion', titulo: textosDelLibro.control.resumen.situacion },
  { clave: 'operacionId', titulo: T.columnas.operacionId },
]

/** CU-192 · los movimientos del período sin asiento o con uno que no coincide. */
@Component({
  selector: 'ap-movimientos-por-revisar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChipEstado, EstadosDePaginas, EstadoVacio, Fecha, ListaDeOpciones, Monto, RouterLink, TablaDeDatos],
  template: `
    <h2>{{ t.titulo }}</h2>
    <ap-lista-de-opciones [etiqueta]="t.situacion" [opciones]="opciones" textoVacio="Todos" [(valor)]="situacion" />
    <ap-estados-de-paginas [titulo]="t.titulo" [paginas]="paginas" [textoCargando]="t.cargando" [textoError]="t.error">
      <ap-tabla-de-datos [titulo]="t.titulo" [tituloVisible]="false" [columnas]="columnas" [filas]="paginas.filas()" [identidad]="identidad">
        <ng-template #celda let-m let-columna="columna">
          @switch (columna.clave) {
            @case ('tipo') { {{ nombre(m.tipo) }} }
            @case ('ocurridoEn') { <ap-fecha [iso]="m.ocurridoEn" /> }
            @case ('situacion') { <ap-chip-estado [tono]="situaciones[m.situacion]!.tono">{{ situaciones[m.situacion]!.texto }}</ap-chip-estado> }
            @case ('importe') { <ap-monto [monto]="m.importe.monto" [moneda]="m.importe.moneda" [etiqueta]="columna.titulo" /> }
            @default { <a class="enlace" [routerLink]="['/contabilidad/operaciones', m.clase, m.operacionId]" [attr.title]="m.operacionId">{{ t.ver }}</a> }
          }
        </ng-template>
      </ap-tabla-de-datos>
      <ap-estado-vacio vacio [titulo]="t.vacio" [explicacion]="t.vacioAyuda" />
    </ap-estados-de-paginas>
  `,
  styleUrl: '../asientos/enlace.css',
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    h2 { margin: 0; font: var(--t-cuerpo-fuerte); }
    ap-lista-de-opciones { max-width: 20rem; }
  `,
})
export class MovimientosPorRevisar {
  readonly periodo = input.required<Filtros>()
  protected readonly t = T
  protected readonly columnas = COLUMNAS
  protected readonly nombre = nombreDelTipo
  protected readonly situaciones = SITUACION_CONTABLE
  protected readonly identidad = (m: MovimientoContable) => m.transaccionId
  protected readonly opciones = opcionesDe(T.opciones)
  protected readonly situacion = signal('')
  private readonly filtros = computed<Filtros>(() => ({ ...this.periodo(), ...(this.situacion() ? { situacion: this.situacion() } : {}) }))
  protected readonly paginas = crearPaginasPorNumero(libroContable().porRevisar, this.filtros, 10)
}
