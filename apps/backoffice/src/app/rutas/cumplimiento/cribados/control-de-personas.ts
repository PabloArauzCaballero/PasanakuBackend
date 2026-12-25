import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { ControlDePersonasVista } from 'clientes/angular/cumplimiento'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { textosCribados } from '../textos-cribados'

export type CargaDelControlDePersonas = { tipo: 'cargando' } | { tipo: 'listo'; control: ControlDePersonasVista } | { tipo: 'error'; error: ErrorTraducido }

const T = textosCribados.control

/** Presentacional · cómo está el control de personas y las dos firmas que lo aplican (R-UIF-25). Solo cantidades. */
@Component({
  selector: 'ap-control-de-personas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, EstadoDeError, Esqueleto],
  template: `
    <section aria-labelledby="titulo-control-personas">
      <div class="cabecera">
        <h2 id="titulo-control-personas">{{ t.titulo }}</h2>
        <ap-boton variante="secundario" [deshabilitado]="carga().tipo === 'cargando'" (pulsado)="actualizar.emit()">{{ t.actualizar }}</ap-boton>
      </div>
      @let c = carga();
      @switch (c.tipo) {
        @case ('cargando') { <ap-esqueleto [lineas]="2" [etiqueta]="t.cargando" /> }
        @case ('error') { <ap-estado-de-error [titulo]="t.error" [mensaje]="c.error.mensaje" [trazaId]="c.error.trazaId" (reintentar)="actualizar.emit()" /> }
        @case ('listo') {
          @switch (c.control.estado) {
            @case ('APAGADO') { <ap-alerta tono="error" [titulo]="t.APAGADO">{{ t.apagadoDetalle }}</ap-alerta> }
            @case ('SOLO_CUENTA') { <ap-alerta tono="aviso" [titulo]="t.SOLO_CUENTA">{{ t.soloCuentaDetalle }}</ap-alerta> }
            @case ('APLICA') { <ap-alerta tono="ok">{{ t.APLICA }}</ap-alerta> }
          }
          @if (c.control.estado !== 'APAGADO') {
            <dl>
              @for (n of numeros(); track n.rotulo) { <div><dt>{{ n.rotulo }}</dt><dd>{{ n.valor }}</dd></div> }
            </dl>
            @if (c.control.esperando > 0 && c.control.esperandoDesde) { <p>{{ t.esperandoDesde(fecha(c.control.esperandoDesde)) }}</p> }
          }
          @if (c.control.estado === 'SOLO_CUENTA') {
            @if (c.control.propuesto) {
              <p>{{ t.propuesto }}</p>
              @if (puedeDecidir()) { <div><ap-boton variante="primario" (pulsado)="aprobar.emit()">{{ textoAprobar }}</ap-boton></div> }
            } @else if (!c.control.recorridoCompleto) { <p>{{ t.contando }}</p> }
            @else if (puedeDecidir()) { <div><ap-boton variante="primario" (pulsado)="proponer.emit()">{{ textoProponer }}</ap-boton></div> }
          }
        }
      }
    </section>
  `,
  styles: `
    section { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); }
    .cabecera { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: var(--s2); }
    h2 { margin: 0; font: var(--t-cuerpo-fuerte); }
    dl { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 10rem), 1fr)); gap: var(--s2); margin: 0; }
    dl div { display: flex; flex-direction: column-reverse; justify-content: flex-end; padding: var(--s3); border-radius: var(--r-md); background: var(--surface-2); }
    dt { color: var(--text-2); font: var(--t-cuerpo-chico); }
    dd { margin: 0; font: var(--t-cuerpo-fuerte); font-variant-numeric: tabular-nums; }
    p { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class ControlDePersonas {
  readonly carga = input.required<CargaDelControlDePersonas>()
  readonly puedeDecidir = input(false)
  readonly actualizar = output()
  readonly proponer = output()
  readonly aprobar = output()
  protected readonly t = T
  protected readonly textoProponer = textosCribados.acciones.proponer.boton
  protected readonly textoAprobar = textosCribados.acciones.aprobar.boton
  protected readonly fecha = (iso: string) => formatearFecha(iso)
  protected readonly numeros = computed(() => {
    const c = this.carga()
    if (c.tipo !== 'listo') return []
    const claves = ['personas', 'fuertes', 'aRevisar', 'sinDocumento', 'esperando'] as const
    return claves.map((k) => ({ rotulo: T.numeros[k], valor: c.control[k] }))
  })
}
