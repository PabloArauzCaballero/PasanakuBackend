import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Monto } from '@aportaya/ui/monto/monto'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { TarjetaKPI } from '@aportaya/ui/tarjeta-kpi/tarjeta-kpi'
import type { ControlContable } from '../dominio/cu192-libro'
import { nombreDelTipo, SITUACION_CONTABLE, textosDelLibro } from '../textos-del-libro'

type Grupo = ControlContable['porRevisar'][number]
const T = textosDelLibro.control
const COLUMNAS: Columna<Grupo>[] = [
  { clave: 'tipo', titulo: T.resumen.tipo },
  { clave: 'situacion', titulo: T.resumen.situacion },
  { clave: 'cantidad', titulo: T.resumen.cantidad, numerica: true },
  { clave: 'importe', titulo: T.resumen.importe, numerica: true },
]

/** CU-192 · cuántos y por cuánto. Suma cantidades de movimientos; los importes llegan sumados por el servidor, por moneda. */
@Component({
  selector: 'ap-resumen-del-control',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, ChipEstado, Monto, TablaDeDatos, TarjetaKPI],
  template: `
    <div class="kpis">
      <ap-tarjeta-kpi [etiqueta]="t.kpi.faltan" [valor]="faltan() + ''" [tono]="faltan() > 0 ? 'error' : 'ok'" [pista]="t.kpi.de(control().movimientosRevisados, 'movimientos')" />
      <ap-tarjeta-kpi [etiqueta]="t.kpi.noCoinciden" [valor]="noCoinciden() + ''" [tono]="noCoinciden() > 0 ? 'error' : 'ok'" [pista]="t.kpi.de(control().movimientosRevisados, 'movimientos')" />
      <ap-tarjeta-kpi [etiqueta]="t.kpi.sinRegla" [valor]="sinRegla() + ''" [tono]="sinRegla() > 0 ? 'aviso' : 'neutro'" [pista]="t.kpi.de(control().movimientosRevisados, 'movimientos')" />
      <ap-tarjeta-kpi [etiqueta]="t.kpi.noCuadran" [valor]="control().asientosQueNoCuadran + ''" [tono]="control().asientosQueNoCuadran > 0 ? 'error' : 'ok'" [pista]="t.kpi.de(control().asientosRevisados, 'asientos')" />
    </div>
    @if (faltan() === 0 && noCoinciden() === 0 && control().asientosQueNoCuadran === 0) { <ap-alerta tono="ok">{{ t.todoEnOrden }}</ap-alerta> }
    @if (control().porRevisar.length > 0) {
      <h2>{{ t.resumen.titulo }}</h2>
      <ap-tabla-de-datos [titulo]="t.resumen.titulo" [tituloVisible]="false" [columnas]="columnas" [filas]="control().porRevisar" [identidad]="identidad">
        <ng-template #celda let-g let-columna="columna">
          @switch (columna.clave) {
            @case ('tipo') { {{ nombre(g.tipo) }} }
            @case ('situacion') { <ap-chip-estado [tono]="situaciones[g.situacion]!.tono">{{ situaciones[g.situacion]!.texto }}</ap-chip-estado> }
            @case ('importe') { <ap-monto [monto]="g.importe.monto" [moneda]="g.importe.moneda" [etiqueta]="columna.titulo" /> }
            @default { {{ g.cantidad }} }
          }
        </ng-template>
      </ap-tabla-de-datos>
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 12rem), 1fr)); gap: var(--s3); }
    h2 { margin: 0; font: var(--t-cuerpo-fuerte); }
  `,
})
export class ResumenDelControl {
  readonly control = input.required<ControlContable>()
  protected readonly t = T
  protected readonly columnas = COLUMNAS
  protected readonly nombre = nombreDelTipo
  protected readonly situaciones = SITUACION_CONTABLE
  protected readonly identidad = (g: Grupo) => `${g.tipo}|${g.situacion}|${g.importe.moneda}`
  protected readonly faltan = computed(() => this.cantidad('SIN_ASIENTO'))
  protected readonly noCoinciden = computed(() => this.cantidad('ASIENTO_NO_COINCIDE'))
  protected readonly sinRegla = computed(() => this.cantidad('SIN_REGLA_CONTABLE'))

  private cantidad(situacion: string): number {
    return this.control().porRevisar.reduce((n, g) => (g.situacion === situacion ? n + g.cantidad : n), 0)
  }
}
