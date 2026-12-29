import { DatePipe } from '@angular/common'
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { DialogoDeActo } from '../compartido/dialogo-de-acto'
import { accionesDeExcepciones, excepcionesDeSegregacion, type ExcepcionDeSegregacion } from '../dominio/excepciones-de-segregacion'

type Resolucion = { e: ExcepcionDeSegregacion; modo: 'aprobar' | 'rechazar' }
const PROPOSITO = 'Las excepciones temporales de segregación que esperan a una segunda persona o siguen vigentes.'

/**
 * La segunda persona de la excepción temporal (CU-08, ADR-095). Aprobar y rechazar solo se ofrecen con
 * `SEGREGACION_EXCEPCION_APROBAR`; que no sea quien la pidió ni quien la recibe lo exige el servidor (AP-CU08-04).
 */
@Component({
  selector: 'ap-pantalla-excepciones',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ChipEstado, DatePipe, DialogoDeActo, EstadoDePantalla],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Sistemas · Identidad" titulo="Excepciones de segregación" [descripcion]="proposito">
        <ap-boton acciones variante="fantasma" icono="recarga" [deshabilitado]="recurso.isLoading()" (pulsado)="recurso.reload()">Actualizar</ap-boton>
      </ap-cabecera-de-pagina>
      @if (aviso(); as a) { <ap-alerta tono="ok" titulo="Listo">{{ a }}</ap-alerta> }
      <ap-estado-de-pantalla [recurso]="recurso" [vacio]="estaVacio" mensajeVacio="No hay excepciones pendientes ni vigentes." explicacionVacio="Se piden desde «Usuarios internos», al asignar un rol que choca con otro." etiquetaDeCarga="Cargando excepciones" (reintentar)="recurso.reload()">
        <ul class="lista">
          @for (e of excepciones(); track e.id) {
            <li>
              <div class="que">
                <strong><code>{{ e.rolCodigo }}</code> para {{ e.usuarioNombre ?? 'una persona sin nombre registrado' }}</strong>
                <span class="sub">Lo pide {{ e.pedidaPorNombre ?? 'alguien que ya no es personal activo' }} · motivo: {{ e.motivo }}</span>
                <span class="sub">Vence el {{ e.venceEn | date: 'dd/MM/yyyy HH:mm' : '-0400' }} (hora de Bolivia)</span>
              </div>
              <ap-chip-estado [tono]="e.estado === 'APROBADA' ? 'ok' : 'neutro'">{{ e.estado }}</ap-chip-estado>
              @if (puedeResolver && e.estado === 'PENDIENTE') {
                <div class="acciones">
                  <ap-boton variante="primario" tamano="sm" (pulsado)="resolver.set({ e, modo: 'aprobar' })">Aprobar</ap-boton>
                  <ap-boton variante="fantasma" tamano="sm" (pulsado)="resolver.set({ e, modo: 'rechazar' })">Rechazar</ap-boton>
                </div>
              }
            </li>
          }
        </ul>
      </ap-estado-de-pantalla>

      @if (resolver(); as r) {
        <ap-dialogo-de-acto [atadura]="{ acto: r.modo === 'aprobar' ? 'APROBAR_SOLICITUD_DE_ROL' : 'RECHAZAR_SOLICITUD_DE_ROL', recurso: r.e.id }" [titulo]="(r.modo === 'aprobar' ? 'Aprobar' : 'Rechazar') + ' excepción ' + r.e.rolCodigo" [textoDeConfirmar]="r.modo === 'aprobar' ? 'Aprobar excepción' : 'Rechazar excepción'" [destructivo]="r.modo === 'rechazar'" [maximoDeMotivo]="160" [efecto]="r.modo === 'aprobar' ? 'La persona recibe el rol ahora y lo pierde al vencer el plazo.' : 'El pedido se descarta y no cambia ningún rol.'" [accion]="accion(r)" [abierto]="true" (abiertoChange)="!$event && resolver.set(null)" (completado)="alResolver(r)">
          <p>{{ r.e.usuarioNombre ?? 'La persona' }} · {{ r.e.motivo }}</p>
        </ap-dialogo-de-acto>
      }
    </section>
  `,
  styles: `
    :host { display: block; min-width: 0; }
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); }
    .lista { display: grid; gap: var(--s2); margin: 0; padding: 0; list-style: none; }
    li { display: flex; flex-wrap: wrap; gap: var(--s3); align-items: center; justify-content: space-between; padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface); }
    .que { display: grid; gap: var(--s1); min-width: 0; }
    .sub { font: var(--t-ayuda); color: var(--text-2); overflow-wrap: anywhere; }
    code { font-family: var(--mono); }
    .acciones { display: flex; gap: var(--s2); }
  `,
})
export class PantallaExcepciones {
  protected readonly proposito = PROPOSITO
  private readonly acciones = accionesDeExcepciones()
  protected readonly recurso = excepcionesDeSegregacion()
  protected readonly excepciones = computed(() => (this.recurso.hasValue() ? this.recurso.value() : []))
  protected readonly puedeResolver = inject(Sesion).permisos().includes('SEGREGACION_EXCEPCION_APROBAR')
  protected readonly resolver = signal<Resolucion | null>(null)
  protected readonly aviso = signal<string | null>(null)
  protected readonly estaVacio = (l: ExcepcionDeSegregacion[]) => l.length === 0

  constructor() {
    inject(ExplicadorDeVista).fijar(PROPOSITO)
  }

  protected accion({ e, modo }: Resolucion) {
    return (evidenciaMfa: string, motivo: string) => this.acciones[modo](e.id, { motivo, evidenciaMfa })
  }
  protected alResolver({ modo }: Resolucion): void {
    this.aviso.set(modo === 'aprobar' ? 'La excepción quedó aprobada: el rol está dado hasta su vencimiento.' : 'La excepción se rechazó: no cambió ningún rol.')
    this.recurso.reload()
  }
}
