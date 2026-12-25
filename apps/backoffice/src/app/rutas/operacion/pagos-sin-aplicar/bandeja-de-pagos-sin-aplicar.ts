import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { fechaComoSeVe, montoComoSeVe } from '../comun/como-se-ve'
import { crearListadoPorCursor } from '../comun/listado-por-cursor'
import { ListadoPorCursorVista } from '../comun/listado-por-cursor-vista'
import { DialogoProponerResolucion } from './dialogo-proponer-resolucion'
import { DialogoRevisarResolucion } from './dialogo-revisar-resolucion'
import { pedidorDePagosSinAplicar, type PagoSinAplicar } from './dominio/cu173-pagos-sin-aplicar'
import { textosPagosSinAplicar } from './textos'

const T = textosPagosSinAplicar
const COLUMNAS: Columna<PagoSinAplicar>[] = [
  { clave: 'recibidoEn', titulo: 'Entró el' },
  { clave: 'monto', titulo: 'Importe', numerica: true },
  { clave: 'motivo', titulo: 'Por qué no se aplicó' },
  { clave: 'referencia', titulo: 'Referencia' },
  { clave: 'estado', titulo: 'Estado' },
]
type Abierto = { que: 'proponer' | 'aprobar' | 'rechazar'; pago: PagoSinAplicar }

/**
 * CU-173 · la bandeja de Tesorería con la plata confirmada que no se pudo acreditar. Quien propuso no ve los botones de revisar
 * lo suyo; el servidor lo vuelve a exigir (AP-CU173-03), igual que el permiso.
 */
@Component({
  selector: 'ap-bandeja-de-pagos-sin-aplicar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ChipEstado, DialogoProponerResolucion, DialogoRevisarResolucion, Fecha, ListadoPorCursorVista, Monto],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <div aria-live="polite">@if (aviso()) { <ap-alerta tono="ok">{{ aviso() }}</ap-alerta> }</div>
      <ap-listado-por-cursor [titulo]="t.titulo" [columnas]="COLUMNAS" [fuente]="l" [exportables]="[]" [identidad]="identidad" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [textoDenegado]="t.denegado" nombreDeRegistros="pagos" nombreDeRegistro="pago">
        <ng-template #celda let-p let-columna="columna">
          @switch (columna.clave) {
            @case ('recibidoEn') { <ap-fecha [iso]="p.recibidoEn" /> }
            @case ('monto') { @if (p.monto) { <ap-monto [monto]="p.monto.monto" [moneda]="p.monto.moneda" etiqueta="Importe" /> } @else { Sin importe } }
            @case ('motivo') { {{ motivoDe(p) }} }
            @case ('referencia') { <span class="referencia">{{ p.referencia ?? '—' }}</span> }
            @default { <ap-chip-estado [tono]="p.estado === 'PENDIENTE' ? 'aviso' : p.estado === 'APLICADO' ? 'ok' : 'neutro'">{{ estadoDe(p) }}</ap-chip-estado> }
          }
        </ng-template>
        <ng-template #acciones let-p>
          @if (puedeOperar() && p.estado === 'PENDIENTE') {
            <div class="acciones">
              @if (!p.propuesta) {
                <ap-boton variante="secundario" (pulsado)="abrir('proponer', p)">Proponer</ap-boton>
              } @else if (esMia(p)) {
                <span class="espera">Espera a otra persona</span>
              } @else {
                <ap-boton variante="secundario" (pulsado)="abrir('aprobar', p)">Aprobar</ap-boton>
                <ap-boton variante="secundario" (pulsado)="abrir('rechazar', p)">Rechazar</ap-boton>
              }
            </div>
          }
        </ng-template>
      </ap-listado-por-cursor>
      @if (abierto(); as a) {
        @if (a.que === 'proponer') {
          <ap-dialogo-proponer-resolucion [pago]="a.pago" (cerrar)="abierto.set(null)" (propuesto)="listo('Propuesta enviada. La tiene que revisar otra persona de Tesorería.')" />
        } @else if (a.pago.propuesta) {
          <ap-dialogo-revisar-resolucion [propuesta]="a.pago.propuesta" [aprueba]="a.que === 'aprobar'" (cerrar)="abierto.set(null)" (revisado)="listo(a.que === 'aprobar' ? 'Listo: el pago quedó resuelto.' : 'Propuesta rechazada. El pago sigue pendiente.')" />
        }
      }
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
    .referencia { overflow-wrap: anywhere; }
    .espera { color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class BandejaDePagosSinAplicar {
  constructor() {
    inject(ExplicadorDeVista).fijar(T.proposito)
  }
  private readonly sesion = inject(Sesion)
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly identidad = (p: PagoSinAplicar) => p.id
  protected readonly puedeOperar = computed(() => this.sesion.puede('TESORERIA_OPERAR'))
  protected readonly abierto = signal<Abierto | null>(null)
  protected readonly aviso = signal('')
  protected readonly l = crearListadoPorCursor({
    pedir: pedidorDePagosSinAplicar(),
    camposDeBusqueda: ['id', 'referencia', (p) => T.motivos[p.motivo], (p) => (p.monto ? montoComoSeVe(p.monto) : ''), (p) => fechaComoSeVe(p.recibidoEn)],
    filtrosDeServidor: [{ nombre: 'estado', etiqueta: T.estado, textoTodos: T.estados.PENDIENTE, opciones: (['APLICADO', 'ANULADO'] as const).map((e) => ({ valor: e, texto: T.estados[e] })) }],
  })

  /** La fila llega sin tipo a la plantilla de celda: el texto se busca acá, donde el tipo se comprueba. */
  protected readonly motivoDe = (p: PagoSinAplicar): string => T.motivos[p.motivo]
  protected readonly estadoDe = (p: PagoSinAplicar): string => (p.propuesta ? 'En revisión' : T.estados[p.estado])

  protected esMia(p: PagoSinAplicar): boolean {
    return this.sesion.sujeto() !== null && p.propuesta?.propuestaPor === this.sesion.sujeto()
  }

  protected abrir(que: Abierto['que'], pago: PagoSinAplicar): void {
    this.aviso.set('')
    this.abierto.set({ que, pago })
  }

  protected listo(aviso: string): void {
    this.abierto.set(null)
    this.aviso.set(aviso)
    this.l.recargar()
  }
}
