import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { formatearDia } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import type { ControlDeOperaciones } from 'clientes/angular/cumplimiento'
import { textosOperaciones } from '../textos-operaciones-uif'

/** Presentacional · R-UIF-23: lo que se volvió a medir al corregir una cotización, con las dos medidas. Sin personas. */
@Component({
  selector: 'ap-mediciones-corregidas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, ChipEstado, Monto],
  template: `
    @let c = control();
    <h3 id="titulo-corregidas">{{ t.titulo }}</h3>
    <p>{{ t.explicacion }}</p>
    @if (c.porVolverAMedir > 0) { <ap-alerta tono="aviso">{{ t.esperando(c.porVolverAMedir) }}</ap-alerta> }
    @if (c.formulariosMedidosDeNuevo.length) {
      <h4 id="titulo-formularios-de-nuevo">{{ t.formularios }}</h4>
      <ul aria-labelledby="titulo-formularios-de-nuevo">
        @for (f of c.formulariosMedidosDeNuevo; track f.registroId) {
          <li>
            <strong>{{ f.formulario }} · {{ f.periodo }}</strong>
            <ap-chip-estado [tono]="f.alcanza ? 'neutro' : 'aviso'">{{ f.alcanza ? t.sigue : t.yaNo }}</ap-chip-estado>
            <span>{{ t.antes }} <ap-monto [monto]="f.antesUsd.monto" moneda="USD" /></span>
            <span>{{ t.ahora }} <ap-monto [monto]="f.ahoraUsd.monto" moneda="USD" /></span>
            <span>{{ t.umbral }} <ap-monto [monto]="f.umbralUsd.monto" moneda="USD" /></span>
            <code>{{ f.registroId }}</code>
          </li>
        }
      </ul>
      @if (c.formulariosMedidosDeNuevo.length < c.totalFormulariosMedidosDeNuevo) { <p>{{ primeras(c.formulariosMedidosDeNuevo.length, c.totalFormulariosMedidosDeNuevo) }}</p> }
    }
    @if (c.corregidas.length) {
      <h4 id="titulo-operaciones-de-nuevo">{{ t.operaciones }}</h4>
      <ul aria-labelledby="titulo-operaciones-de-nuevo">
        @for (o of c.corregidas; track o.transaccionId + o.corregidaEn) {
          <li>
            <strong>{{ dia(o.fechaOperacion) }}</strong>
            <span>{{ t.antes }} <ap-monto [monto]="o.antesUsd.monto" moneda="USD" /> {{ t.cambio(legible(o.cambioAntes)) }}</span>
            <span>{{ t.ahora }} <ap-monto [monto]="o.ahoraUsd.monto" moneda="USD" /> {{ t.cambio(legible(o.cambioAhora)) }}</span>
            <code>{{ o.transaccionId }}</code>
          </li>
        }
      </ul>
      @if (c.corregidas.length < c.totalCorregidas) { <p>{{ primeras(c.corregidas.length, c.totalCorregidas) }}</p> }
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s2); }
    h3, h4 { margin: 0; font: var(--t-cuerpo-fuerte); }
    h4 { font: var(--t-cuerpo-chico); color: var(--text-2); }
    ul { display: grid; gap: var(--s2); margin: 0; padding: 0; list-style: none; }
    li { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s1) var(--s3); padding: var(--s2) var(--s3); border-radius: var(--r-md); background: var(--surface-2); font: var(--t-cuerpo-chico); }
    code { overflow-wrap: anywhere; color: var(--text-2); }
    p { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class MedicionesCorregidas {
  readonly control = input.required<ControlDeOperaciones>()
  protected readonly t = textosOperaciones.control.corregidas
  protected readonly primeras = textosOperaciones.control.primeras
  protected readonly dia = formatearDia
  /** `6.960000` se lee 6,96: sin los ceros que solo rellenan la precisión de la base. */
  protected readonly legible = (valor: string) => valor.replace(/(\.\d\d\d*?)0+$/, '$1').replace('.', ',')
}
