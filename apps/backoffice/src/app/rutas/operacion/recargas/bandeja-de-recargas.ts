import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { ActivatedRoute, Router } from '@angular/router'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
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
import { type ItemRecarga, pedidorDeRecargas } from './dominio/cu10-recargas'
import { textosRecargas } from './textos'

const T = textosRecargas.bandeja
const C = T.columnas
const COLUMNAS: Columna<ItemRecarga>[] = [
  { clave: 'solicitadaEn', titulo: C.solicitadaEn },
  { clave: 'estado', titulo: C.estado },
  { clave: 'medio', titulo: C.medio },
  { clave: 'bruto', titulo: C.bruto, numerica: true },
  { clave: 'acreditara', titulo: C.acreditara, numerica: true },
  { clave: 'expiraEn', titulo: C.expiraEn },
]
/** El estado nunca viaja solo por color (95.4.6): el chip lleva el texto del estado y el tono lo refuerza. */
const tonoDe = (estado: string): 'ok' | 'aviso' | 'error' | 'neutro' =>
  estado === 'ACREDITADA' ? 'ok' : estado === 'PENDIENTE' ? 'aviso' : estado === 'RECHAZADA' ? 'error' : 'neutro'
const EXPORTABLES: ColumnaExportable<ItemRecarga>[] = [
  { clave: 'ordenRecargaId', titulo: C.ordenRecargaId },
  { clave: 'solicitadaEn', titulo: C.solicitadaEn, valor: (r) => fechaComoSeVe(r.solicitadaEn) },
  { clave: 'estado', titulo: C.estado },
  { clave: 'medio', titulo: C.medio },
  { clave: 'bruto', titulo: C.bruto, valor: (r) => montoComoSeVe(r.bruto) },
  { clave: 'acreditara', titulo: C.acreditara, valor: (r) => montoComoSeVe(r.acreditara) },
  { clave: 'expiraEn', titulo: C.expiraEn, valor: (r) => fechaComoSeVe(r.expiraEn) },
]

/**
 * CU-10 · bandeja de recargas para operación (`listarRecargas`, cursor descendente, exige `RECARGA_VER`). Es de solo
 * lectura: la acción de fila abre la ficha de la orden (`FichaDeRecarga`, `verRecargaParaOperacion`).
 */
@Component({
  selector: 'ap-bandeja-de-recargas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, CabeceraDePagina, ChipEstado, Fecha, Monto, ListadoPorCursorVista],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <ap-listado-por-cursor [titulo]="t.titulo" [columnas]="COLUMNAS" [fuente]="l" [exportables]="EXPORTABLES" [identidad]="identidad" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [textoDenegado]="t.denegado" nombreDeRegistros="recargas" nombreDeRegistro="recarga">
        <ng-template #celda let-r let-columna="columna">
          @switch (columna.clave) {
            @case ('solicitadaEn') { <ap-fecha [iso]="r.solicitadaEn" /> }
            @case ('expiraEn') { <ap-fecha [iso]="r.expiraEn" /> }
            @case ('estado') { <ap-chip-estado [tono]="tono(r.estado)">{{ r.estado }}</ap-chip-estado> }
            @case ('medio') { {{ r.medio }} }
            @default { <ap-monto [monto]="r[columna.clave].monto" [moneda]="r[columna.clave].moneda" [etiqueta]="columna.titulo" /> }
          }
        </ng-template>
        <ng-template #acciones let-r>
          <ap-acciones-de-fila [fila]="'recarga ' + r.ordenRecargaId" [ver]="true" [textoVer]="t.ver" (verPulsado)="abrir(r)" />
        </ng-template>
      </ap-listado-por-cursor>
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
  `,
})
export class BandejaDeRecargas {
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }
  private readonly router = inject(Router)
  private readonly ruta = inject(ActivatedRoute)

  /** La ficha se pide por id al servidor (`verRecargaParaOperacion`): sirve también como enlace profundo. */
  protected abrir(r: ItemRecarga): void {
    void this.router.navigate([r.ordenRecargaId], { relativeTo: this.ruta })
  }
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly tono = tonoDe
  protected readonly identidad = (r: ItemRecarga) => r.ordenRecargaId
  protected readonly l = crearListadoPorCursor({
    pedir: pedidorDeRecargas(),
    camposDeBusqueda: ['ordenRecargaId', (r) => r.estado, (r) => r.medio, (r) => montoComoSeVe(r.bruto), (r) => fechaComoSeVe(r.solicitadaEn)],
    filtrosLocales: [{ nombre: 'estado', etiqueta: C.estado, valor: (r) => r.estado }],
  })
}
