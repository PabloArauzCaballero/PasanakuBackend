import { ChangeDetectionStrategy, Component, computed, input, model } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Casilla } from '@aportaya/ui/casilla/casilla'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { recursoDeSucursales } from './dominio/api-de-usuarios'
import { AREAS, conPermiso, DE_DINERO, faltaDe, sinDinero, type Acceso, type MiAlcance, type Permiso, type Plantilla } from './dominio/permisos'
import { OPCIONES_DE_PLANTILLA } from './dominio/usuarios'

/**
 * CU-145 · Qué puede hacer una persona y dónde: una plantilla o permisos uno por uno, en todas las sucursales o en algunas.
 * Lo que quien administra no tiene se VE y no se puede marcar, con el porqué dicho: esconderlo parecería que no existe.
 */
@Component({
  selector: 'ap-editor-de-acceso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Casilla, Esqueleto, GrupoRadio],
  template: `
    <ap-grupo-radio etiqueta="Qué puede hacer" variante="tarjetas" [opciones]="opciones()" [elegido]="acceso().plantilla" (elegidoChange)="elegir($event)" />
    @if (acceso().plantilla === 'A_MEDIDA') {
      @if (limitado()) { <p class="nota">Lo que aparece apagado es lo que vos no tenés: no se lo podés dar a otra persona.</p> }
      @if (!acceso().todas) { <p class="nota">La billetera y la cuenta bancaria son de todo el negocio: no se dan a quien trabaja en algunas sucursales.</p> }
      <div class="areas">
        @for (a of areas; track a.area) {
          <fieldset>
            <legend>{{ a.area }}</legend>
            @for (f of a.filas; track f.permiso) {
              <ap-casilla [marcada]="acceso().permisos.has(f.permiso)" [deshabilitada]="!sePuedeDar(f.permiso)" (marcadaChange)="permiso(f.permiso, $event)">{{ f.texto }}</ap-casilla>
            }
          </fieldset>
        }
      </div>
      @if (intento() && falta() === 'permisos') { <p class="error" role="alert">Elegí al menos una acción.</p> }
    }
    @if (acceso().plantilla === 'ADMIN') { <p class="nota">Quien administra trabaja en todas las sucursales.</p> }
    @else {
      <ap-grupo-radio etiqueta="Dónde" [opciones]="donde()" [elegido]="acceso().todas ? 'todas' : 'algunas'" (elegidoChange)="alcance($event === 'todas')" />
      @if (!acceso().todas) {
        <p class="nota">Ve solo las ventas de esas sucursales. La billetera y la analítica no, porque son de todo el negocio.</p>
        @if (sucursales.isLoading()) { <ap-esqueleto forma="filas" [lineas]="2" etiqueta="Cargando las sucursales" /> }
        @else if (activas().length) {
          <fieldset>
            <legend>Sucursales</legend>
            @for (s of activas(); track s.sucursalId) {
              <ap-casilla [marcada]="acceso().sucursales.has(s.sucursalId)" [deshabilitada]="!enMiSucursal(s.sucursalId)" (marcadaChange)="sucursal(s.sucursalId, $event)">{{ s.nombre }}</ap-casilla>
            }
          </fieldset>
        } @else if (sucursales.error() && !sinSucursales()) { <ap-alerta tono="error">No pudimos cargar las sucursales. Cerrá y volvé a abrir para intentar de nuevo.</ap-alerta> }
        @else { <ap-alerta tono="info">Tu negocio todavía no tiene sucursales cargadas. Elegí «En todo el negocio» o cargá una primero.</ap-alerta> }
        @if (intento() && falta() === 'sucursales') { <p class="error" role="alert">Elegí al menos una sucursal.</p> }
      }
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }
    /* El control nativo va oculto con posición absoluta: sin esto queda fuera del cajón que se desplaza y el foco por teclado no lo trae a la vista. */
    ap-casilla, ap-grupo-radio { display: block; position: relative; }
    .areas { display: grid; gap: var(--s4); grid-template-columns: repeat(auto-fit, minmax(min(100%, calc(var(--s7) * 4)), 1fr)); }
    fieldset { display: grid; align-content: start; justify-items: start; min-width: 0; margin: 0; padding: 0; border: 0; }
    legend { padding: 0; font: var(--t-cuerpo-fuerte); color: var(--text); }
    .nota { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
    .error { margin: 0; color: var(--err-texto); font: var(--t-cuerpo-chico); }
  `,
})
export class EditorDeAcceso {
  readonly acceso = model.required<Acceso>()
  readonly miAlcance = input.required<MiAlcance>()
  /** Ya se intentó guardar: recién ahí se marca lo que falta. */
  readonly intento = input(false)

  protected readonly areas = AREAS
  protected readonly falta = computed(() => faltaDe(this.acceso()))
  /** Sin el dato de mis permisos (servidor anterior), no se apaga nada: decide el servidor. */
  protected readonly tengo = (p: Permiso) => !this.miAlcance().permisos.size || this.miAlcance().permisos.has(p)
  protected readonly sePuedeDar = (p: Permiso) => this.tengo(p) && (this.acceso().todas || !DE_DINERO.has(p))
  protected readonly enMiSucursal = (id: string) => this.miAlcance().todas || this.miAlcance().sucursales.has(id)
  protected readonly limitado = computed(() => AREAS.some((a) => a.filas.some((f) => !this.tengo(f.permiso))))
  /** Una plantilla que incluye algo que no tengo no se ofrece: solo quien administra todo reparte Administración. */
  protected readonly opciones = computed(() => (this.limitado() || !this.miAlcance().todas ? OPCIONES_DE_PLANTILLA.filter((o) => o.valor === 'A_MEDIDA' || o.valor === this.acceso().plantilla) : OPCIONES_DE_PLANTILLA))
  protected readonly donde = computed(() => [...(this.miAlcance().todas ? [{ valor: 'todas', texto: 'En todo el negocio' }] : []), { valor: 'algunas', texto: 'Solo en algunas sucursales' }])
  protected readonly sucursales = recursoDeSucursales(() => this.acceso().plantilla !== 'ADMIN' && !this.acceso().todas)
  protected readonly activas = computed(() => (this.sucursales.hasValue() ? this.sucursales.value().items : []).filter((s) => s.estado === 'ACTIVA' || this.acceso().sucursales.has(s.sucursalId)))
  protected readonly sinSucursales = computed(() => (this.sucursales.error() as { estado?: number } | undefined)?.estado === 404)

  protected poner(parte: Partial<Acceso>): void {
    this.acceso.update((a) => ({ ...a, ...parte }))
  }
  /** Pasar a «a medida» parte de lo que ya tenía: se ajusta, no se arranca de cero. Administración es siempre en todas. */
  protected elegir(v: string | null): void {
    const plantilla = v as Plantilla
    const mios = new Set([...this.acceso().permisos].filter(this.tengo))
    this.poner({ plantilla, ...(plantilla === 'A_MEDIDA' ? { permisos: mios } : {}), ...(plantilla === 'ADMIN' ? { todas: true } : {}) })
  }
  /** Al limitar a algunas sucursales, el dinero se desmarca a la vista: no se quita recién al guardar. */
  protected alcance(todas: boolean): void {
    this.poner({ todas, ...(todas ? {} : { permisos: sinDinero(this.acceso().permisos) }) })
  }
  protected permiso(p: Permiso, si: boolean): void {
    this.poner({ permisos: conPermiso(this.acceso().permisos, p, si) })
  }
  protected sucursal(id: string, si: boolean): void {
    const s = new Set(this.acceso().sucursales)
    if (si) s.add(id)
    else s.delete(id)
    this.poner({ sucursales: s })
  }
}
