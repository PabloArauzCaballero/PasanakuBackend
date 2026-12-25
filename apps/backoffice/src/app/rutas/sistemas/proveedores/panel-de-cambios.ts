import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import type { CambioDeProveedor } from 'clientes/angular/notificaciones/model/cambioDeProveedor'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { resumenDeCambio } from './dominio/operacion-de-proveedor'

/** E6 · Los cambios que esperan a otra persona. Presentacional: qué se resuelve lo decide la pantalla. */
@Component({
  selector: 'ap-panel-de-cambios',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, ChipEstado, Fecha],
  template: `
    @if (pendientes().length) {
      <section aria-labelledby="titulo-cambios" class="panel">
        <h2 id="titulo-cambios">Esperan a una segunda persona</h2>
        <ul>
          @for (c of pendientes(); track c.id) {
            <li>
              <div class="que">
                <strong>{{ resumen(c) }}</strong>
                <span class="sub">{{ c.motivo }}</span>
                <span class="sub">Pedido el <ap-fecha [iso]="c.propuestoEn" /></span>
              </div>
              @if (c.propuestoPorMi) {
                <ap-chip-estado tono="info">Lo pediste vos: lo resuelve otra persona</ap-chip-estado>
              } @else if (puedeResolver()) {
                <div class="acciones">
                  <ap-boton variante="primario" tamano="sm" (pulsado)="resolver.emit({ cambio: c, aprueba: true })">Aprobar</ap-boton>
                  <ap-boton variante="fantasma" tamano="sm" (pulsado)="resolver.emit({ cambio: c, aprueba: false })">Rechazar</ap-boton>
                </div>
              }
            </li>
          }
        </ul>
      </section>
    }
  `,
  styles: `
    .panel { display: grid; gap: var(--s3); }
    h2 { margin: 0; font: var(--t-titulo-3); }
    ul { display: grid; gap: var(--s2); margin: 0; padding: 0; list-style: none; }
    li { display: flex; flex-wrap: wrap; gap: var(--s3); align-items: center; justify-content: space-between; padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface); box-shadow: var(--sombra-1); }
    .que { display: grid; gap: var(--s1); min-width: 0; }
    .sub { font: var(--t-ayuda); color: var(--text-2); overflow-wrap: anywhere; }
    .acciones { display: flex; gap: var(--s2); }
    ap-chip-estado { white-space: normal; }
  `,
})
export class PanelDeCambios {
  readonly cambios = input<readonly CambioDeProveedor[]>([])
  readonly puedeResolver = input(false)
  readonly resolver = output<{ cambio: CambioDeProveedor; aprueba: boolean }>()
  protected readonly pendientes = computed(() => this.cambios().filter((c) => c.estado === 'PENDIENTE'))
  protected readonly resumen = resumenDeCambio
}
