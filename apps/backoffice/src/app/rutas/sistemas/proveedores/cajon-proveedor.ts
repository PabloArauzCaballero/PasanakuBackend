import { ChangeDetectionStrategy, Component, computed, input, model, output } from '@angular/core'
import type { CambioDeProveedor } from 'clientes/angular/notificaciones/model/cambioDeProveedor'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { SeccionClaveValor } from '@aportaya/ui/seccion-clave-valor/seccion-clave-valor'
import { AUN_NO_HABILITADO } from './dominio/cambios-de-proveedor'
import { accionesDe, comoResponde, comoTrabaja, NOMBRE_DE_ACCION, porQueNoSeCambia, resumenDeCambio, type AccionDeProveedor, type ProveedorConOperacion } from './dominio/operacion-de-proveedor'

/**
 * E6 · La ficha de un proveedor: cómo trabaja, cómo responde, qué cambios tuvo y, si es de mensajería y el rol alcanza, qué se
 * puede pedir. Presentacional: los datos y las acciones son de la pantalla.
 */
@Component({
  selector: 'ap-cajon-proveedor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CajonLateral, SeccionClaveValor],
  template: `
    <ap-cajon-lateral [titulo]="proveedor()?.nombre ?? 'Proveedor'" [(abierto)]="abierto">
      @if (proveedor(); as p) {
        <!-- Enfocable: sin acciones no hay otro control adentro, y con teclado no se podría bajar a leer el resto. -->
        <div class="cuerpo" tabindex="0" role="group" aria-label="Datos del proveedor">
          <ap-seccion-clave-valor titulo="Cómo trabaja" [items]="trabaja()" />
          <ap-seccion-clave-valor titulo="Cómo responde" [descripcion]="'«Sin medición» quiere decir que nadie lo midió, no que sea cero.'" [items]="responde()" />
          @if (historial().length) {
            <section aria-labelledby="titulo-historial" class="bloque">
              <h2 id="titulo-historial">Últimos cambios</h2>
              <ul>
                @for (c of historial(); track c.id) { <li><strong>{{ resumen(c) }}</strong> · {{ estado(c) }}<span class="sub">{{ c.motivo }}</span></li> }
              </ul>
            </section>
          }
          <section aria-labelledby="titulo-acciones" class="bloque">
            <h2 id="titulo-acciones">Pedir un cambio</h2>
            @if (motivo(); as motivo) { <ap-alerta tono="info">{{ motivo }}</ap-alerta> }
            @if (acciones().length && !habilitado()) {
              <ap-alerta tono="info">{{ aunNo }}</ap-alerta>
            } @else if (pendiente(); as c) {
              <p>Ya hay un cambio esperando aprobación: {{ resumen(c) }}.</p>
            } @else if (acciones().length && !puedePedir()) {
              <p>Tu rol puede mirar los proveedores, pero no cambiarlos: hace falta el rol de administrador de la plataforma.</p>
            } @else if (acciones().length) {
              <p>Lo tiene que aprobar otra persona antes de aplicarse.</p>
              <div class="botones">
                @for (a of acciones(); track a) { <ap-boton [variante]="a === 'APAGAR' ? 'peligro' : 'secundario'" (pulsado)="pedir.emit(a)">{{ nombre[a] }}</ap-boton> }
              </div>
            }
          </section>
        </div>
      }
      <ap-boton acciones variante="fantasma" icono="cerrar" (pulsado)="abierto.set(false)">Cerrar</ap-boton>
    </ap-cajon-lateral>
  `,
  styles: `
    .cuerpo { display: grid; gap: var(--s4); }
    .cuerpo:focus-visible { outline: var(--borde-foco) solid var(--brand); outline-offset: var(--borde-desfase); }
    .bloque { display: grid; gap: var(--s2); }
    h2 { margin: 0; font: var(--t-cuerpo-fuerte); color: var(--text); }
    p { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-2); }
    ul { display: grid; gap: var(--s2); margin: 0; padding: 0; list-style: none; font: var(--t-cuerpo-chico); }
    .sub { display: block; color: var(--text-2); overflow-wrap: anywhere; }
    .botones { display: flex; flex-wrap: wrap; gap: var(--s2); }
  `,
})
export class CajonProveedor {
  readonly proveedor = input<ProveedorConOperacion | null>(null)
  readonly cambios = input<readonly CambioDeProveedor[]>([])
  readonly puedePedir = input(false)
  readonly habilitado = input(false)
  readonly abierto = model(false)
  readonly pedir = output<AccionDeProveedor>()
  protected readonly nombre = NOMBRE_DE_ACCION
  protected readonly aunNo = AUN_NO_HABILITADO
  protected readonly resumen = resumenDeCambio

  private con<T>(f: (p: ProveedorConOperacion) => T, sin: T): T {
    const p = this.proveedor()
    return p ? f(p) : sin
  }
  protected readonly trabaja = computed(() => this.con(comoTrabaja, []))
  protected readonly responde = computed(() => this.con(comoResponde, []))
  protected readonly acciones = computed(() => this.con(accionesDe, []))
  /** Con los cambios apagados alcanza con decir eso: «acá solo se cambia la prioridad» lo contradiría. */
  protected readonly motivo = computed(() => (this.acciones().length && !this.habilitado() ? null : this.con(porQueNoSeCambia, null)))
  private readonly suyos = computed(() => this.cambios().filter((c) => c.proveedorId === this.proveedor()?.id))
  protected readonly pendiente = computed(() => this.suyos().find((c) => c.estado === 'PENDIENTE'))
  protected readonly historial = computed(() => this.suyos().filter((c) => c.estado !== 'PENDIENTE').slice(0, 5))
  protected estado(c: CambioDeProveedor): string {
    const cuando = c.revisadoEn ? ` el ${formatearFecha(c.revisadoEn)}` : ''
    return c.estado === 'APLICADO' ? `aplicado${cuando}` : `rechazado${cuando}: ${c.motivoRechazo ?? 'sin motivo'}`
  }
}
