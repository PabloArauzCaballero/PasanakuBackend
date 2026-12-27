import { ChangeDetectionStrategy, Component, computed, signal } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { libroContable, type DesembolsoEnLista } from '../dominio/cu192-libro'
import { errorLeido } from '../listado/paginas-por-numero'
import { textosDelLibro } from '../textos-del-libro'

const T = textosDelLibro.control.entregas
const TANDA = 50
const COLUMNAS: Columna<DesembolsoEnLista>[] = [
  { clave: 'creadaEn', titulo: T.columnas.creadaEn },
  { clave: 'monto', titulo: T.columnas.monto, numerica: true },
  { clave: 'entregaId', titulo: T.columnas.entregaId },
]

/**
 * CU-192 · las entregas pagadas que no llegaron al libro. El libro solo no lo puede saber (es otro servicio): se piden los
 * desembolsos acreditados y se pregunta cuáles tienen asiento. Va de a 50 y dice cuántos revisó, para que nadie lea «ninguno de
 * los que miré» como «ninguno».
 */
@Component({
  selector: 'ap-entregas-sin-asiento',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Esqueleto, EstadoDeError, EstadoVacio, Fecha, Monto, RouterLink, TablaDeDatos],
  template: `
    <h2>{{ t.titulo }}</h2>
    <p class="nota">{{ t.explicacion }}</p>
    @if (error()?.estado === 403) { <ap-estado-vacio motivo="porPermiso" titulo="No tenés acceso a esto." [explicacion]="t.denegado" /> }
    @else {
      @if (revisados() > 0) {
        <ap-alerta [tono]="faltantes().length > 0 ? 'error' : 'ok'">{{ faltantes().length > 0 ? t.revisados(faltantes().length, revisados()) : t.completas(revisados()) }}</ap-alerta>
      }
      @if (faltantes().length > 0) {
        <ap-tabla-de-datos [titulo]="t.titulo" [tituloVisible]="false" [columnas]="columnas" [filas]="faltantes()" [identidad]="identidad">
          <ng-template #celda let-d let-columna="columna">
            @switch (columna.clave) {
              @case ('creadaEn') { <ap-fecha [iso]="d.creadaEn" /> }
              @case ('monto') { <ap-monto [monto]="d.monto.monto" [moneda]="d.monto.moneda" [etiqueta]="columna.titulo" /> }
              @default { <a class="enlace" [routerLink]="['/contabilidad/operaciones/ENTREGA', d.entregaId]" [attr.title]="d.entregaId">{{ t.ver }}</a> }
            }
          </ng-template>
        </ap-tabla-de-datos>
      }
      @if (cargando()) { <ap-esqueleto [lineas]="2" [etiqueta]="t.cargando" /> }
      @else if (error(); as e) { <ap-estado-de-error [titulo]="t.error" [mensaje]="e.mensaje" [trazaId]="e.trazaId" (reintentar)="revisar()" /> }
      @else if (revisados() === 0) { <p class="nota">{{ t.ninguna }}</p> }
      @else if (siguiente()) { <div><ap-boton (pulsado)="revisar()">{{ t.mas }}</ap-boton></div> }
      @else { <p class="nota">{{ t.fin }}</p> }
    }
  `,
  styleUrl: '../asientos/enlace.css',
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    h2 { margin: 0; font: var(--t-cuerpo-fuerte); }
    .nota { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); max-width: 70ch; }
  `,
})
export class EntregasSinAsiento {
  protected readonly t = T
  protected readonly columnas = COLUMNAS
  protected readonly identidad = (d: DesembolsoEnLista) => d.ordenId
  protected readonly cargando = signal(false)
  protected readonly error = signal<ErrorTraducido | null>(null)
  protected readonly revisados = signal(0)
  protected readonly faltantes = signal<DesembolsoEnLista[]>([])
  private readonly cursor = signal<{ a: string; b: string } | null>(null)
  protected readonly siguiente = computed(() => this.cursor() !== null)
  private readonly libro = libroContable()

  constructor() {
    void this.revisar()
  }

  protected async revisar(): Promise<void> {
    if (this.cargando()) return
    this.cargando.set(true)
    this.error.set(null)
    try {
      const tanda = await this.libro.entregasAcreditadas(TANDA, this.cursor())
      const asentadas = new Set(tanda.enElLibro.filter((o) => o.asiento).map((o) => o.operacionId))
      this.faltantes.update((f) => [...f, ...tanda.desembolsos.filter((d) => !asentadas.has(d.entregaId))])
      this.revisados.update((n) => n + tanda.desembolsos.length)
      this.cursor.set(tanda.siguiente)
    } catch (e) {
      this.error.set(errorLeido(e))
    } finally {
      this.cargando.set(false)
    }
  }
}
