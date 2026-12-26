import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Pestanas, type Pestana } from '@aportaya/ui/pestanas/pestanas'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { BandejaDePagosSinAplicar } from './bandeja-de-pagos-sin-aplicar'
import { origenCuotas } from './dominio/cu173-cuotas'
import { origenRecargas } from './dominio/cu174-recargas'
import { ORIGEN } from './dominio/origen'
import { RecargosPorDevolver } from './recargos-por-devolver'
import { textosPagosSinAplicar } from './textos'

const PESTANAS: Pestana[] = [
  { valor: 'cuotas', texto: 'Cuotas' },
  { valor: 'recargas', texto: 'Recargas' },
  { valor: 'recargos', texto: 'Recargos por devolver' },
]

@Component({
  selector: 'ap-cuotas-sin-aplicar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [BandejaDePagosSinAplicar],
  providers: [{ provide: ORIGEN, useFactory: origenCuotas }],
  template: `<ap-bandeja-de-pagos-sin-aplicar />`,
})
export class CuotasSinAplicar {}

@Component({
  selector: 'ap-recargas-sin-acreditar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [BandejaDePagosSinAplicar],
  providers: [{ provide: ORIGEN, useFactory: origenRecargas }],
  template: `<ap-bandeja-de-pagos-sin-aplicar />`,
})
export class RecargasSinAcreditar {}

/** Tesorería mira en un solo lugar la plata sin destino, sea de una cuota (CU-173) o de una recarga (CU-174), y los recargos que hay que devolver (CU-19). */
@Component({
  selector: 'ap-pantalla-de-pagos-sin-aplicar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, CuotasSinAplicar, Pestanas, RecargasSinAcreditar, RecargosPorDevolver],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <ap-pestanas etiqueta="De qué era el pago" [pestanas]="PESTANAS" [(elegida)]="pestana" />
      <div role="tabpanel" [id]="'panel-' + pestana()" [attr.aria-labelledby]="'pestana-' + pestana()">
        @if (pestana() === 'cuotas') {
          <ap-cuotas-sin-aplicar />
        } @else if (pestana() === 'recargas') {
          <ap-recargas-sin-acreditar />
        } @else {
          <ap-recargos-por-devolver />
        }
      </div>
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    [role='tabpanel'] { min-width: 0; }
  `,
})
export class PantallaDePagosSinAplicar {
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }
  protected readonly t = textosPagosSinAplicar
  protected readonly PESTANAS = PESTANAS
  protected readonly pestana = signal('cuotas')
}
