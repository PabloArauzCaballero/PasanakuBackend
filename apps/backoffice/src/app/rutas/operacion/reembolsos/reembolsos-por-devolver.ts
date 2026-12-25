import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { fechaComoSeVe } from '../comun/como-se-ve'
import { crearListadoPorCursor } from '../comun/listado-por-cursor'
import { ListadoPorCursorVista } from '../comun/listado-por-cursor-vista'
import { diasEsperando, pedidorDeReembolsosPorDevolver, type ReembolsoPorDevolver } from './dominio/cu19-por-devolver'
import { textosPorDevolver } from './textos'

const T = textosPorDevolver
const C = T.columnas
const canalDe = (r: ReembolsoPorDevolver) => T.canales[r.canal] ?? r.canal
const motivoDe = (r: ReembolsoPorDevolver) => T.motivos[r.motivo] ?? r.motivo
const esperaDe = (r: ReembolsoPorDevolver) => T.espera(diasEsperando(r.aprobadoEn))

const COLUMNAS: Columna<ReembolsoPorDevolver>[] = [
  { clave: 'aprobadoEn', titulo: C.aprobadoEn },
  { clave: 'monto', titulo: C.monto, numerica: true },
  { clave: 'canal', titulo: C.canal },
  { clave: 'motivo', titulo: C.motivo },
  { clave: 'pagoId', titulo: C.pagoId },
]
const EXPORTABLES: ColumnaExportable<ReembolsoPorDevolver>[] = [
  { clave: 'reembolsoId', titulo: C.reembolsoId },
  { clave: 'aprobadoEn', titulo: C.aprobadoEn, valor: (r) => fechaComoSeVe(r.aprobadoEn) },
  { clave: 'monto', titulo: C.monto, valor: (r) => `${r.monto.moneda} ${r.monto.monto}` },
  { clave: 'canal', titulo: C.canal, valor: canalDe },
  { clave: 'motivo', titulo: C.motivo, valor: motivoDe },
  { clave: 'pagoId', titulo: C.pagoId },
]

/** CU-19 · lo que falta devolver, del más viejo al más nuevo. Solo lectura: todavía no está decidido a dónde vuelve esa plata. */
@Component({
  selector: 'ap-reembolsos-por-devolver',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, Fecha, ListadoPorCursorVista, Monto],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <ap-listado-por-cursor [titulo]="t.titulo" [columnas]="COLUMNAS" [fuente]="l" [exportables]="EXPORTABLES" [identidad]="identidad" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [textoDenegado]="t.denegado" nombreDeRegistros="reembolsos" nombreDeRegistro="reembolso">
        <ng-template #celda let-r let-columna="columna">
          @switch (columna.clave) {
            @case ('aprobadoEn') { <ap-fecha [iso]="r.aprobadoEn" /> <small>{{ esperaDe(r) }}</small> }
            @case ('monto') { <ap-monto [monto]="r.monto.monto" [moneda]="r.monto.moneda" etiqueta="Monto por devolver" /> }
            @case ('canal') { {{ canalDe(r) }} }
            @case ('motivo') { <span class="largo">{{ motivoDe(r) }}</span> }
            @default { <span class="id" [attr.title]="r.pagoId">{{ r.pagoId }}</span> }
          }
        </ng-template>
      </ap-listado-por-cursor>
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    .id { display: inline-block; max-width: 10ch; overflow: hidden; text-overflow: ellipsis; vertical-align: bottom; font-family: var(--mono); font-size: .92em; }
    .largo { display: block; min-width: 12ch; white-space: normal; }
    small { display: block; color: var(--text-2); }
  `,
})
export class ReembolsosPorDevolver {
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly canalDe = canalDe
  protected readonly motivoDe = motivoDe
  protected readonly esperaDe = esperaDe
  protected readonly identidad = (r: ReembolsoPorDevolver) => r.reembolsoId
  protected readonly l = crearListadoPorCursor({
    pedir: pedidorDeReembolsosPorDevolver(),
    camposDeBusqueda: ['pagoId', 'reembolsoId', (r) => r.monto.monto, canalDe, motivoDe],
    filtrosDeServidor: [],
    filtrosLocales: [{ nombre: 'canal', etiqueta: C.canal, valor: (r) => r.canal, texto: (v) => T.canales[v] ?? v }],
  })
}
