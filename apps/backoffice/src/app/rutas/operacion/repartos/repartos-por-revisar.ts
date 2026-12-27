import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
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
import { CierresPorRevisar } from './cierres-por-revisar'
import { pedidorDeRepartos, type Reparto } from './dominio/cu215-repartos'
import { textosRepartos } from './textos'

const T = textosRepartos
const C = T.columnas
type Motivo = keyof typeof T.motivos
const CLAVES = ['creadoEn', 'tipo', 'monto', 'motivoDeEspera', 'grupoId', 'usuarioId'] as const
const COLUMNAS: Columna<Reparto>[] = CLAVES.map((clave) => ({ clave, titulo: C[clave], numerica: clave === 'monto' }))
const tipoDe = (r: Reparto) => T.tipos[r.tipo] ?? r.tipo
const motivoDe = (r: Reparto) => (r.motivoDeEspera ? (T.motivos[r.motivoDeEspera] ?? r.motivoDeEspera) : T.sinMotivo)
const EXPORTABLES: ColumnaExportable<Reparto>[] = [
  { clave: 'repartoId', titulo: C.repartoId },
  { clave: 'creadoEn', titulo: C.creadoEn, valor: (r) => fechaComoSeVe(r.creadoEn) },
  { clave: 'tipo', titulo: C.tipo, valor: tipoDe },
  { clave: 'monto', titulo: C.monto, valor: (r) => montoComoSeVe(r.monto) },
  { clave: 'motivoDeEspera', titulo: C.motivoDeEspera, valor: motivoDe },
  { clave: 'grupoId', titulo: C.grupoId },
  { clave: 'usuarioId', titulo: C.usuarioId },
]

/**
 * CU-215 · lo que espera pago al terminar un grupo, con su motivo, para Tesorería. **No tiene acciones**: el pago sale
 * solo cuando se resuelve lo que lo frena, y ordenarlo a mano sería mover la plata del grupo a discreción (regla 91.5).
 */
@Component({
  selector: 'ap-repartos-por-revisar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, ChipEstado, Fecha, Monto, ListadoPorCursorVista, CierresPorRevisar],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Tesorería" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <ap-listado-por-cursor [exportable]="true" [titulo]="t.titulo" [columnas]="COLUMNAS" [fuente]="l" [exportables]="EXPORTABLES" [identidad]="identidad" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [textoDenegado]="t.denegado" nombreDeRegistros="pagos" nombreDeRegistro="pago">
        <ng-template #celda let-r let-columna="columna">
          @switch (columna.clave) {
            @case ('creadoEn') { <ap-fecha [iso]="r.creadoEn" /> }
            @case ('tipo') { {{ tipoDe(r) }} }
            @case ('monto') { <ap-monto [monto]="r.monto.monto" [moneda]="r.monto.moneda" [etiqueta]="columna.titulo" /> }
            @case ('motivoDeEspera') { <ap-chip-estado [tono]="r.motivoDeEspera ? 'aviso' : 'info'">{{ motivoDe(r) }}</ap-chip-estado> }
            @default { <span class="id" [attr.title]="r[columna.clave]">{{ r[columna.clave] }}</span> }
          }
        </ng-template>
      </ap-listado-por-cursor>
      <ap-cierres-por-revisar />
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    /* Identificadores en una línea, recortados con «…»: el valor completo va en el title y en la descarga. */
    .id { display: inline-block; max-width: 10ch; overflow: hidden; text-overflow: ellipsis; vertical-align: bottom; font-family: var(--mono); font-size: .92em; }
  `,
})
export class RepartosPorRevisar {
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly tipoDe = tipoDe
  protected readonly motivoDe = motivoDe
  protected readonly identidad = (r: Reparto) => r.repartoId
  protected readonly l = crearListadoPorCursor({
    pedir: pedidorDeRepartos(),
    camposDeBusqueda: ['grupoId', 'usuarioId', 'repartoId', (r) => montoComoSeVe(r.monto), tipoDe, motivoDe],
    filtrosLocales: [
      { nombre: 'motivo', etiqueta: C.motivoDeEspera, valor: (r) => r.motivoDeEspera ?? '', texto: (v) => T.motivos[v as Motivo] ?? T.sinMotivo },
      { nombre: 'tipo', etiqueta: C.tipo, valor: (r) => r.tipo, texto: (v) => T.tipos[v as Reparto['tipo']] ?? v },
    ],
  })
}
