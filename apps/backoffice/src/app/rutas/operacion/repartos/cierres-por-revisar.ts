import { ChangeDetectionStrategy, Component } from '@angular/core'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { fechaComoSeVe, montoComoSeVe } from '../comun/como-se-ve'
import { crearListadoPorCursor } from '../comun/listado-por-cursor'
import { ListadoPorCursorVista } from '../comun/listado-por-cursor-vista'
import { pedidorDeCierres, type CierrePorRevisar } from './dominio/cu215-cierres'
import { textosCierres } from './textos'

const T = textosCierres
const C = T.columnas
const CLAVES = ['recibidoEn', 'motivo', 'queda', 'grupoId'] as const
const COLUMNAS: Columna<CierrePorRevisar>[] = CLAVES.map((clave) => ({ clave, titulo: C[clave], numerica: clave === 'queda' }))
const motivoDe = (c: CierrePorRevisar) => T.motivos[c.motivo] ?? c.motivo
/** Mientras falta un asiento todavía no se sabe cuánto queda: no se muestra un cero. */
const quedaDe = (c: CierrePorRevisar) => (c.motivo === 'QUEDA_PLATA_SIN_DUENO' && c.queda ? c.queda : null)
const EXPORTABLES: ColumnaExportable<CierrePorRevisar>[] = [
  { clave: 'recibidoEn', titulo: C.recibidoEn, valor: (c) => fechaComoSeVe(c.recibidoEn) },
  { clave: 'motivo', titulo: C.motivo, valor: motivoDe },
  { clave: 'queda', titulo: C.queda, valor: (c) => (quedaDe(c) ? montoComoSeVe(quedaDe(c)!) : T.sinSaber) },
  { clave: 'grupoId', titulo: C.grupoId },
]

/** CU-215 · los grupos terminados que no cierran en cero. Solo se miran: resolverlos es de una persona, por los caminos de siempre. */
@Component({
  selector: 'ap-cierres-por-revisar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChipEstado, Fecha, Monto, ListadoPorCursorVista],
  template: `
    <section class="bloque" aria-labelledby="cierres-titulo">
      <h2 id="cierres-titulo">{{ t.titulo }}</h2>
      <p>{{ t.proposito }}</p>
      <ap-listado-por-cursor [exportable]="true" [titulo]="t.titulo" [columnas]="COLUMNAS" [fuente]="l" [exportables]="EXPORTABLES" [identidad]="identidad" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [textoDenegado]="t.denegado" nombreDeRegistros="grupos" nombreDeRegistro="grupo">
        <ng-template #celda let-c let-columna="columna">
          @switch (columna.clave) {
            @case ('recibidoEn') { <ap-fecha [iso]="c.recibidoEn" /> }
            @case ('motivo') { <ap-chip-estado tono="aviso">{{ motivoDe(c) }}</ap-chip-estado> }
            @case ('queda') {
              @if (quedaDe(c); as q) { <ap-monto [monto]="q.monto" [moneda]="q.moneda" [etiqueta]="columna.titulo" /> } @else { {{ t.sinSaber }} }
            }
            @default { <span class="id" [attr.title]="c.grupoId">{{ c.grupoId }}</span> }
          }
        </ng-template>
      </ap-listado-por-cursor>
    </section>
  `,
  styles: `
    .bloque { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; }
    h2 { margin: 0; font: var(--t-titulo-3); color: var(--text); }
    p { margin: 0; max-width: 72ch; font: var(--t-cuerpo-chico); color: var(--text-2); }
    .id { display: inline-block; max-width: 10ch; overflow: hidden; text-overflow: ellipsis; vertical-align: bottom; font-family: var(--mono); font-size: .92em; }
  `,
})
export class CierresPorRevisar {
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly motivoDe = motivoDe
  protected readonly quedaDe = quedaDe
  protected readonly identidad = (c: CierrePorRevisar) => c.cierreId
  protected readonly l = crearListadoPorCursor({
    pedir: pedidorDeCierres(),
    camposDeBusqueda: ['grupoId', motivoDe, (c) => (quedaDe(c) ? montoComoSeVe(quedaDe(c)!) : '')],
    filtrosLocales: [{ nombre: 'motivo', etiqueta: C.motivo, valor: (c) => c.motivo, texto: (v) => T.motivos[v as CierrePorRevisar['motivo']] ?? v }],
  })
}
