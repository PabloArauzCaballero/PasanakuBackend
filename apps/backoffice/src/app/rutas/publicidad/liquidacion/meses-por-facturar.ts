import { ChangeDetectionStrategy, Component, computed, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { importeSinMoneda } from '../../operacion/comun/importe-sin-moneda'
import type { PedidoDeConsumo } from '../consulta-de-consumo'
import { recursoDePendientes, type LiquidacionPendiente, type PaginaDePendientes } from '../dominio/cu114-pendientes'
import { textosPublicidad } from '../textos'

/** CU-114 · lo consumido que ninguna factura cobró: los meses sin liquidar y los que recibieron consumo después. */
@Component({
  selector: 'ap-meses-por-facturar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, EstadoDePantalla, TablaDeDatos],
  template: `
    <h2>{{ t.titulo }}</h2>
    <ap-estado-de-pantalla [recurso]="pagina" [vacio]="sinFilas" [mensajeVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [etiquetaDeCarga]="t.cargando" (reintentar)="pagina.reload()">
      <ap-tabla-de-datos [titulo]="t.titulo" [tituloVisible]="false" [columnas]="columnas" [filas]="filas()" [identidad]="identidad" [plantillaDeCelda]="celda" />
      @if (hayMas()) { <ap-alerta tono="info">{{ t.hayMas }}</ap-alerta> }
    </ap-estado-de-pantalla>
    <ng-template #celda let-fila let-columna="columna">
      @switch (columna.clave) {
        @case ('liquidado') {
          @if (fila.facturadoDeMas !== '0.00') { {{ t.deMas(cifra(fila.facturadoDeMas) + ' ' + fila.moneda) }} } @else if (fila.liquidado) { {{ t.vaEnLaSiguiente }} } @else {
            <ap-boton variante="secundario" (pulsado)="elegir(fila)">{{ t.revisar }}<span class="oculto"> {{ fila.periodo }} de {{ fila.razonSocialFacturacion }}</span></ap-boton>
          }
        }
        @default { {{ textoDe(fila, columna.clave) }} }
      }
    </ng-template>
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; }
    .oculto { position: absolute; width: var(--borde-fino); height: var(--borde-fino); overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
    h2 { margin: 0; font: var(--t-titulo-3); color: var(--text); }
  `,
})
export class MesesPorFacturar {
  readonly elegido = output<PedidoDeConsumo>()
  protected readonly t = textosPublicidad.porFacturar
  protected readonly cifra = importeSinMoneda
  protected readonly pagina = recursoDePendientes()
  /** En error, `value()` lanza: se lee solo si hay valor. */
  protected readonly filas = computed(() => (this.pagina.hasValue() ? this.pagina.value().items : []))
  protected readonly hayMas = computed(() => this.pagina.hasValue() && !!this.pagina.value().proximoPeriodo)
  protected readonly sinFilas = (p: PaginaDePendientes) => p.items.length === 0
  protected readonly identidad = (f: LiquidacionPendiente) => `${f.cuentaPublicitariaId}/${f.periodo}`
  protected readonly columnas: Columna<LiquidacionPendiente>[] = [
    { clave: 'razonSocialFacturacion', titulo: 'Anunciante' },
    { clave: 'periodo', titulo: 'Mes' },
    { clave: 'consumo', titulo: 'Consumido', numerica: true },
    { clave: 'facturado', titulo: 'Facturado', numerica: true },
    { clave: 'pendiente', titulo: 'Falta facturar', numerica: true },
    { clave: 'liquidado', titulo: 'Qué hacer' },
  ]

  recargar(): void {
    this.pagina.reload()
  }

  protected textoDe(f: LiquidacionPendiente, clave: string): string {
    if (clave === 'consumo' || clave === 'facturado' || clave === 'pendiente') return `${importeSinMoneda(f[clave])} ${f.moneda}`
    return clave === 'periodo' ? f.periodo : f.razonSocialFacturacion
  }

  protected elegir(f: LiquidacionPendiente): void {
    this.elegido.emit({ cuenta: f.cuentaPublicitariaId, periodo: f.periodo, anunciante: f.razonSocialFacturacion })
  }
}
