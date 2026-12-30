import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { formatearDia, formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { ControlDeOperaciones } from 'clientes/angular/cumplimiento'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { MedicionesCorregidas } from './mediciones-corregidas'
import { textosOperaciones } from '../textos-operaciones-uif'

export type CargaDelControl = { tipo: 'cargando' } | { tipo: 'listo'; control: ControlDeOperaciones } | { tipo: 'error'; error: ErrorTraducido }

const T = textosOperaciones.control

/** Presentacional · qué formularios faltan y qué operaciones no se midieron. No trae datos: los recibe. */
@Component({
  selector: 'ap-control-de-operaciones',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, EstadoDeError, Esqueleto, MedicionesCorregidas],
  template: `
    <section aria-labelledby="titulo-control">
      <div class="cabecera">
        <h2 id="titulo-control">{{ t.titulo }}</h2>
        <ap-boton variante="secundario" [deshabilitado]="carga().tipo === 'cargando'" (pulsado)="actualizar.emit()">{{ t.actualizar }}</ap-boton>
      </div>
      @let c = carga();
      @switch (c.tipo) {
        @case ('cargando') { <ap-esqueleto [lineas]="2" [etiqueta]="t.cargando" /> }
        @case ('error') { <ap-estado-de-error [titulo]="t.error" [mensaje]="c.error.mensaje" [trazaId]="c.error.trazaId" (reintentar)="actualizar.emit()" /> }
        @case ('listo') {
          @if (alDia()) { <ap-alerta tono="ok">{{ t.alDia(dia(c.control.desde), dia(c.control.hasta)) }}</ap-alerta> }
          @if (c.control.vigenciaDesde; as desde) {
            <p>{{ t.vigencia(dia(desde)) }} @if (c.control.totalAnteriores > 0) { {{ t.anteriores(c.control.totalAnteriores) }} }</p>
          }
          @if (c.control.totalSinFormulario > 0) {
            <ap-alerta tono="error" [titulo]="t.sinFormulario(c.control.totalSinFormulario)">{{ t.explicacionSinFormulario }}</ap-alerta>
            <ul [attr.aria-label]="t.sinFormulario(c.control.totalSinFormulario)">
              @for (o of c.control.sinFormulario; track o.transaccionId + o.formulario) {
                <li><strong>{{ o.formulario }}</strong> <span>{{ dia(o.fechaOperacion) }}</span> <code>{{ o.transaccionId }}</code></li>
              }
            </ul>
            @if (c.control.sinFormulario.length < c.control.totalSinFormulario) { <p>{{ t.primeras(c.control.sinFormulario.length, c.control.totalSinFormulario) }}</p> }
          }
          @if (c.control.totalFueraDeReporte > 0) {
            <ap-alerta tono="error" [titulo]="t.fueraDeReporte(c.control.totalFueraDeReporte)">{{ t.explicacionFueraDeReporte }}</ap-alerta>
            <ul [attr.aria-label]="t.fueraDeReporte(c.control.totalFueraDeReporte)">
              @for (o of c.control.fueraDeReporte; track o.registroId) {
                <li><strong>{{ o.formulario }} · {{ o.periodo }}</strong> <span>{{ t.antiguedad(fecha(o.registradaEn), dias(o.registradaEn)) }}</span> <code>{{ o.registroId }}</code></li>
              }
            </ul>
            @if (c.control.fueraDeReporte.length < c.control.totalFueraDeReporte) { <p>{{ t.primeras(c.control.fueraDeReporte.length, c.control.totalFueraDeReporte) }}</p> }
          }
          @if (c.control.totalSinMedir > 0) {
            <ap-alerta tono="aviso" [titulo]="t.sinMedir(c.control.totalSinMedir)">{{ t.explicacionSinMedir }}</ap-alerta>
            <ul [attr.aria-label]="t.sinMedir(c.control.totalSinMedir)">
              @for (o of c.control.sinMedir; track o.transaccionId) {
                <li><strong>{{ t.motivos[o.motivo] ?? o.motivo }} ({{ o.moneda }})</strong> <span>{{ dia(o.fechaOperacion) }}</span> <code>{{ o.transaccionId }}</code></li>
              }
            </ul>
            @if (c.control.sinMedir.length < c.control.totalSinMedir) { <p>{{ t.primeras(c.control.sinMedir.length, c.control.totalSinMedir) }}</p> }
          }
          @if (c.control.porVolverAMedir > 0 || c.control.totalCorregidas > 0) { <ap-mediciones-corregidas [control]="c.control" /> }
        }
      }
    </section>
  `,
  styles: `
    section { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); }
    .cabecera { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: var(--s2); }
    h2 { margin: 0; font: var(--t-cuerpo-fuerte); }
    ul { display: grid; gap: var(--s2); margin: 0; padding: 0; list-style: none; }
    li { display: flex; flex-wrap: wrap; gap: var(--s1) var(--s3); padding: var(--s2) var(--s3); border-radius: var(--r-md); background: var(--surface-2); font: var(--t-cuerpo-chico); }
    code { overflow-wrap: anywhere; color: var(--text-2); }
    p { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class ControlDeOperacionesUif {
  readonly carga = input.required<CargaDelControl>()
  readonly actualizar = output()
  protected readonly t = T
  protected readonly dia = formatearDia
  protected readonly fecha = (iso: string) => formatearFecha(iso, false)
  protected readonly dias = (iso: string) => Math.max(0, Math.floor((Date.now() - Date.parse(iso)) / 86_400_000))
  protected readonly alDia = computed(() => {
    const c = this.carga()
    return c.tipo === 'listo' && c.control.totalSinFormulario === 0 && c.control.totalSinMedir === 0 && c.control.totalFueraDeReporte === 0 && c.control.porVolverAMedir === 0
  })
}
