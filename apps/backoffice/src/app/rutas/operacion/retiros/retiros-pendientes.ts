import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { BotonCopiar } from '@aportaya/ui/boton-copiar/boton-copiar'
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
import { esperaEnPalabras, estaDemorado, estaEnfriando, pedidorDeRetirosPendientes, type RetiroPendiente } from './dominio/cu11-retiros-pendientes'
import { textosRetiros } from './textos'

const T = textosRetiros
const CLAVES = ['horasEsperando', 'solicitadoEn', 'de', 'estado', 'neto', 'noAntesDe', 'ordenId'] as const
const COLUMNAS: Columna<RetiroPendiente>[] = CLAVES.map((clave) => ({ clave, titulo: T.columnas[clave], numerica: clave === 'neto' }))
const estadoDe = (r: RetiroPendiente) => T.estados[r.estado] ?? r.estado
const deQuien = (r: RetiroPendiente) => T.de[r.de] ?? r.de
/** Sin descarga: son importes de personas (`exportable` queda apagado, su valor por omisión). */
const SIN_DESCARGA: ColumnaExportable<RetiroPendiente>[] = []

/**
 * CU-11 / CU-149 · condición 133 · los retiros que todavía no salieron, para Tesorería (AUDITORIA_LEER). Solo lectura: la
 * fila no tiene acciones. El orden lo da el servidor (el que más espera, primero); la búsqueda y los filtros trabajan
 * sobre la página cargada. La demora se dice con texto, no solo con color (95.4.6).
 */
@Component({
  selector: 'ap-retiros-pendientes',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [BotonCopiar, CabeceraDePagina, ChipEstado, Fecha, ListadoPorCursorVista, Monto],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <ap-listado-por-cursor [titulo]="t.titulo" [columnas]="COLUMNAS" [fuente]="l" [exportables]="SIN_DESCARGA" [identidad]="identidad" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [textoDenegado]="t.denegado" nombreDeRegistros="retiros" nombreDeRegistro="retiro">
        <ng-template #celda let-r let-columna="columna">
          @switch (columna.clave) {
            @case ('horasEsperando') {
              <span class="espera">{{ espera(r.horasEsperando) }}
                @if (demorado(r)) { <ap-chip-estado tono="aviso">{{ t.demorado }}</ap-chip-estado> }
              </span>
            }
            @case ('solicitadoEn') { <ap-fecha [iso]="r.solicitadoEn" /> }
            @case ('de') { {{ deQuien(r) }} }
            @case ('estado') { {{ estadoDe(r) }} }
            @case ('neto') { <ap-monto [monto]="r.neto.monto" [moneda]="r.neto.moneda" [etiqueta]="columna.titulo" /> }
            @case ('noAntesDe') { @if (enfriando(r)) { <ap-fecha [iso]="r.noAntesDe" /> } @else { {{ r.estado === 'EN_PROCESO' ? t.yaSeEnvio : t.yaPuedeSalir }} } }
            @default { <span class="id"><span class="numero">{{ r.ordenId }}</span><ap-boton-copiar [valor]="r.ordenId" [etiqueta]="'Copiar ' + r.ordenId" /></span> }
          }
        </ng-template>
      </ap-listado-por-cursor>
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    .espera { display: inline-flex; flex-wrap: wrap; align-items: center; gap: var(--s2); }
    /* El número entero, partido en renglones: con «…» no se podía leer con teclado ni al tocar. */
    .id { position: relative; display: inline-flex; align-items: center; } /* relative: el aviso oculto de «Copiado» no se escapa de la tabla. */
    .numero { width: 19ch; white-space: normal; overflow-wrap: anywhere; font-family: var(--mono); font-size: .92em; }
  `,
})
export class RetirosPendientes {
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly SIN_DESCARGA = SIN_DESCARGA
  protected readonly espera = esperaEnPalabras
  protected readonly demorado = estaDemorado
  protected readonly enfriando = estaEnfriando
  protected readonly estadoDe = estadoDe
  protected readonly deQuien = deQuien
  protected readonly identidad = (r: RetiroPendiente) => r.ordenId
  protected readonly l = crearListadoPorCursor({
    pedir: pedidorDeRetirosPendientes(),
    camposDeBusqueda: ['ordenId', (r) => montoComoSeVe(r.neto), (r) => fechaComoSeVe(r.solicitadoEn)],
    filtrosLocales: [
      { nombre: 'espera', etiqueta: T.filtroEspera, valor: (r) => (estaDemorado(r) ? T.demorado : T.aTiempo) },
      { nombre: 'estado', etiqueta: T.columnas.estado, valor: (r) => r.estado, texto: (v) => T.estados[v as keyof typeof T.estados] ?? v },
      { nombre: 'de', etiqueta: T.columnas.de, valor: (r) => r.de, texto: (v) => T.de[v as keyof typeof T.de] ?? v },
    ],
  })
}
