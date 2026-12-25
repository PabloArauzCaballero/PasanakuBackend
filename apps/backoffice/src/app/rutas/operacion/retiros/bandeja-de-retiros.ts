import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { fechaComoSeVe, montoComoSeVe } from '../comun/como-se-ve'
import { crearListadoPorCursor } from '../comun/listado-por-cursor'
import { ListadoPorCursorVista } from '../comun/listado-por-cursor-vista'
import { type ItemRetiro, LecturaDeRetiros } from './dominio/cu11-retiros'
import { textosRetiros } from './textos'

const T = textosRetiros
const C = T.columnas
type Estado = keyof typeof T.estados
const TONO: Record<Estado, 'ok' | 'aviso' | 'error' | 'info' | 'neutro'> = {
  PENDIENTE: 'info', AUTORIZADA: 'info', EN_PROCESO: 'info', PAGADA: 'ok', RECHAZADA: 'neutro', REVERSADA: 'neutro',
}
const IMPORTES: readonly string[] = ['solicitado', 'costo', 'neto']
const CLAVES = ['solicitadaEn', 'estado', 'neto', 'solicitado', 'costo', 'alerta', 'pagadaEn', 'ordenRetiroId'] as const
const COLUMNAS: Columna<ItemRetiro>[] = CLAVES.map((clave) => ({ clave, titulo: C[clave], numerica: IMPORTES.includes(clave) }))
const estadoDe = (r: ItemRetiro) => T.estados[r.estado as Estado] ?? r.estado
const alertaDe = (r: ItemRetiro) => (r.alerta ? (T.alertas[r.alerta as keyof typeof T.alertas] ?? r.alerta) : T.sinDato)
const EXPORTABLES: ColumnaExportable<ItemRetiro>[] = [
  { clave: 'ordenRetiroId', titulo: C.ordenRetiroId },
  { clave: 'solicitadaEn', titulo: C.solicitadaEn, valor: (r) => fechaComoSeVe(r.solicitadaEn) },
  { clave: 'estado', titulo: C.estado, valor: estadoDe },
  { clave: 'neto', titulo: C.neto, valor: (r) => montoComoSeVe(r.neto) },
]

/**
 * CU-11 · bandeja de retiros para operación. Solo lectura: la fila no ofrece acciones porque ninguna existe (F2.L4.M01). El
 * estado y la espera viajan al servidor; sin estado, devuelve los que siguen en curso con los más viejos primero.
 */
@Component({
  selector: 'ap-bandeja-de-retiros',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, CabeceraDePagina, ChipEstado, Fecha, Monto, ListadoPorCursorVista],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      @if (aviso(); as titulo) { <ap-alerta tono="aviso" [titulo]="titulo">{{ t.avisoAyuda }}</ap-alerta> }
      <ap-listado-por-cursor [titulo]="t.titulo" [columnas]="COLUMNAS" [fuente]="l" [exportables]="EXPORTABLES" [identidad]="identidad" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [textoDenegado]="t.denegado" nombreDeRegistros="retiros" nombreDeRegistro="retiro">
        <ng-template #celda let-r let-columna="columna">
          @switch (columna.clave) {
            @case ('solicitadaEn') { <ap-fecha [iso]="r.solicitadaEn" /> }
            @case ('pagadaEn') { @if (r.pagadaEn) { <ap-fecha [iso]="r.pagadaEn" /> } @else { {{ t.sinDato }} } }
            @case ('estado') {
              <span class="estado">
                <ap-chip-estado [tono]="tonoDe(r)">{{ estadoDe(r) }}</ap-chip-estado>
                @if (r.trabado) { <ap-chip-estado tono="aviso">{{ t.trabado }}</ap-chip-estado> }
              </span>
            }
            @case ('alerta') { {{ alertaDe(r) }} }
            @case ('ordenRetiroId') { <span class="id">{{ r.ordenRetiroId }}</span> }
            @default { <ap-monto [monto]="r[columna.clave].monto" [moneda]="r[columna.clave].moneda" [etiqueta]="columna.titulo" /> }
          }
        </ng-template>
      </ap-listado-por-cursor>
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    .estado { display: inline-flex; flex-wrap: wrap; gap: var(--s1); }
    /* Completo y en una línea: es lo que se le pasa al banco, y recortado no sirve para consultar. */
    .id { white-space: nowrap; font-family: var(--mono); font-size: .92em; }
  `,
})
export class BandejaDeRetiros {
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly tonoDe = (r: ItemRetiro) => TONO[r.estado as Estado]
  protected readonly estadoDe = estadoDe
  protected readonly alertaDe = alertaDe
  protected readonly identidad = (r: ItemRetiro) => r.ordenRetiroId
  private readonly lectura = new LecturaDeRetiros()
  protected readonly aviso = computed(() => {
    const n = this.lectura.trabados() ?? 0
    return n === 0 ? null : n === 1 ? T.avisoUno : T.avisoVarios(n)
  })
  protected readonly l = crearListadoPorCursor({
    pedir: this.lectura.pedir,
    camposDeBusqueda: ['ordenRetiroId', estadoDe, (r) => montoComoSeVe(r.neto), (r) => montoComoSeVe(r.solicitado), (r) => fechaComoSeVe(r.solicitadaEn)],
    filtrosDeServidor: [
      {
        nombre: 'estado',
        etiqueta: T.filtroEstado,
        opciones: [...(Object.keys(T.estados) as Estado[]).map((valor) => ({ valor, texto: T.estados[valor] })), { valor: 'TODOS', texto: T.todos }],
        textoTodos: T.enCurso,
      },
      {
        nombre: 'esperaHoras',
        etiqueta: T.filtroEspera,
        opciones: Object.entries(T.esperas).map(([valor, texto]) => ({ valor, texto })),
        textoTodos: T.cualquierEspera,
      },
    ],
  })
}
