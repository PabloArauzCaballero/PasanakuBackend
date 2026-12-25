import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { Sesion } from '../../../nucleo/sesion'
import { fechaComoSeVe, montoComoSeVe } from '../comun/como-se-ve'
import { crearListadoPorCursor } from '../comun/listado-por-cursor'
import { ListadoPorCursorVista } from '../comun/listado-por-cursor-vista'
import { DialogoProponerResolucion } from './dialogo-proponer-resolucion'
import { DialogoRevisarResolucion } from './dialogo-revisar-resolucion'
import { ORIGEN, type PagoSinAplicar } from './dominio/origen'
import { textosPagosSinAplicar } from './textos'

const T = textosPagosSinAplicar
const COLUMNAS: Columna<PagoSinAplicar>[] = [
  { clave: 'entroEn', titulo: 'Entró el' },
  { clave: 'monto', titulo: 'Importe', numerica: true },
  { clave: 'motivo', titulo: 'Por qué no se aplicó' },
  { clave: 'referencia', titulo: 'Referencia' },
  { clave: 'estado', titulo: 'Estado' },
]
type Abierto = { que: 'proponer' | 'aprobar' | 'rechazar'; pago: PagoSinAplicar }

/**
 * La lista de una pestaña: la plata que no se pudo acreditar a una cuota (CU-173) o a un saldo (CU-174), según su `ORIGEN`. Quien
 * propuso no ve los botones de revisar lo suyo; el servidor lo vuelve a exigir, igual que el permiso.
 */
@Component({
  selector: 'ap-bandeja-de-pagos-sin-aplicar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, ChipEstado, DialogoProponerResolucion, DialogoRevisarResolucion, Fecha, ListadoPorCursorVista, Monto],
  template: `
    <div class="lista">
      <div aria-live="polite">@if (aviso()) { <ap-alerta tono="ok">{{ aviso() }}</ap-alerta> }</div>
      <ap-listado-por-cursor [titulo]="t.titulo" [columnas]="COLUMNAS" [fuente]="l" [exportables]="[]" [identidad]="identidad" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="propios.vacio" [explicacionVacio]="propios.explicacionVacio" [textoDenegado]="t.denegado" nombreDeRegistros="pagos" nombreDeRegistro="pago">
        <ng-template #celda let-p let-columna="columna">
          @switch (columna.clave) {
            @case ('entroEn') { <ap-fecha [iso]="p.entroEn" /> }
            @case ('monto') { @if (p.monto) { <ap-monto [monto]="p.monto.monto" [moneda]="p.monto.moneda" etiqueta="Importe" /> } @else { Sin importe } }
            @case ('motivo') { {{ p.motivo }} }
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
    </div>
  `,
  styles: `
    .lista { display: grid; grid-template-columns: minmax(0, 1fr); min-width: 0; }
    ap-alerta { display: block; margin-bottom: var(--s5); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
    .referencia { overflow-wrap: anywhere; }
    .espera { color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class BandejaDePagosSinAplicar {
  private readonly sesion = inject(Sesion)
  private readonly origen = inject(ORIGEN)
  protected readonly t = T
  protected readonly propios = this.origen.textos
  protected readonly COLUMNAS = COLUMNAS
  protected readonly identidad = (p: PagoSinAplicar) => p.id
  protected readonly puedeOperar = computed(() => this.sesion.puede('TESORERIA_OPERAR'))
  protected readonly abierto = signal<Abierto | null>(null)
  protected readonly aviso = signal('')
  protected readonly l = crearListadoPorCursor({
    pedir: this.origen.pedir,
    camposDeBusqueda: ['id', 'referencia', 'motivo', (p) => (p.monto ? montoComoSeVe(p.monto) : ''), (p) => fechaComoSeVe(p.entroEn)],
    filtrosDeServidor: [{ nombre: 'estado', etiqueta: T.estado, textoTodos: T.pendiente, opciones: [this.propios.aplicado, { valor: this.propios.anulado, texto: T.anulado }] }],
  })

  protected estadoDe(p: PagoSinAplicar): string {
    if (p.propuesta) return 'En revisión'
    return p.estado === 'PENDIENTE' ? T.pendiente : p.estado === 'APLICADO' ? this.propios.aplicado.texto : T.anulado
  }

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
