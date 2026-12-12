import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import type { EstadoDeLaMensajeria } from '../dominio/cu80-cu83-mensajeria'
import { ESTADOS_DE_CANAL, RUTA_PROVEEDORES, canalLegible, explicacionDeCanal, textosMensajeria } from './textos-mensajeria'

const t = textosMensajeria.estado

/**
 * Presentacional · el despachador y un renglón por canal: chip con el NOMBRE del estado (nunca solo el color) y una
 * frase con qué significa y qué hacer. «Sin configurar» lleva el enlace real a Sistemas → Proveedores.
 */
@Component({
  selector: 'ap-estado-de-canales',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, ChipEstado, RouterLink],
  template: `
    @if (estado().despachoHabilitado) { <p class="despacho">{{ t.despachoEncendido }}</p> }
    @else { <ap-alerta tono="aviso" titulo="Despachador apagado">{{ t.despachoApagado }}</ap-alerta> }
    <ul class="canales" aria-label="Estado por canal">
      @for (c of estado().canales; track c.canal) {
        <li>
          <span class="canal">{{ canal(c.canal) }}</span>
          <ap-chip-estado [tono]="chip(c.estado).tono">{{ chip(c.estado).chip }}</ap-chip-estado>
          @if (c.estado !== 'ACTIVO') {
            <p class="explicacion">
              {{ explicacion(c.estado, c.proveedoresInactivos) }}
              @if (c.estado === 'SIN_CONFIGURAR') { <a [routerLink]="rutaProveedores">{{ t.irAProveedores }}</a> }
            </p>
          } @else {
            <p class="explicacion">{{ c.proveedoresActivos === 1 ? '1 proveedor activo' : c.proveedoresActivos + ' proveedores activos' }}.</p>
          }
        </li>
      }
    </ul>
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; overflow-wrap: anywhere; }
    .despacho { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-2); }
    .canales { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, 16rem), 1fr)); gap: var(--s3); margin: 0; padding: 0; list-style: none; }
    li { display: grid; grid-template-columns: minmax(0, 1fr) auto; align-items: center; gap: var(--s2); padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface-2); }
    .canal { font-weight: 600; color: var(--text); }
    .explicacion { grid-column: 1 / -1; margin: 0; font: var(--t-cuerpo-chico); color: var(--text-2); }
    a { color: var(--brand-texto); font-weight: 600; }
    a:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class EstadoDeCanales {
  readonly estado = input.required<EstadoDeLaMensajeria>()
  protected readonly t = t
  protected readonly canal = canalLegible
  protected readonly explicacion = explicacionDeCanal
  protected readonly rutaProveedores = RUTA_PROVEEDORES
  protected chip(estado: string) {
    return ESTADOS_DE_CANAL[estado] ?? { chip: estado, tono: 'neutro' as const }
  }
}
