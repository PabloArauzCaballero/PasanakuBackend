import { ChangeDetectionStrategy, Component, computed, inject, input, output, viewChild } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import { Sesion } from '../../../nucleo/sesion'
import { diasSinAviso } from '../../cumplimiento/descargos/dominio/sin-aviso'
import { pasosPosibles, pendienteDe, seCorrige, type ActoDeRestitucion, type Restitucion } from '../dominio/cu245-restituciones'
import { PasoDeRestitucion } from './paso-de-restitucion'
import { ReclamosDeLaRestitucion } from './reclamos-de-la-restitucion'
import { RegistrarPaso } from './registrar-paso'
import { textosRestituciones } from './textos'

/** Una restitución: cuánto falta, qué se hizo y qué se puede hacer ahora. */
@Component({
  selector: 'ap-tarjeta-de-restitucion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, ChipEstado, Fecha, Monto, PasoDeRestitucion, ReclamosDeLaRestitucion, RegistrarPaso, RouterLink],
  template: `
    @let r = restitucion();
    <div class="cabeza">
      <h2>{{ t.falta }} <ap-monto [monto]="r.falta.monto" [moneda]="r.falta.moneda" />&ngsp;<small>{{ t.de }} <ap-monto [monto]="r.importe.monto" [moneda]="r.importe.moneda" /></small></h2>
      <ap-chip-estado [tono]="situacion().tono">{{ situacion().texto }}</ap-chip-estado>
    </div>
    <dl>
      <div><dt>{{ t.reverso }}</dt><dd>{{ r.motivo }}</dd></div>
      <div><dt>{{ t.desde }}</dt><dd><ap-fecha [iso]="r.desde" /> @if (!r.cerrada) { ({{ antiguedad() }}) }</dd></div>
    </dl>
    @if (leeElLibro()) { <a class="enlace" [routerLink]="['/contabilidad/operaciones', 'MOVIMIENTO', r.transaccionOriginalId]">{{ t.operacion }}</a> }
    <h3>{{ t.pasos }}</h3>
    @if (r.actos.length) {
      <ol>@for (a of r.actos; track a.id) { <li><ap-paso-de-restitucion [acto]="a" [corregible]="corregible(a)" (autorizar)="autorizar.emit(a)" (rechazar)="rechazar.emit(a)" (corregir)="paso().abrir(a)" /></li> }</ol>
    } @else { <p>{{ t.sinPasos }}</p> }
    @if (opera() && !r.cerrada) {
      @if (!r.sePuedeCobrar && !r.sePuedeAsumir) { <ap-alerta tono="aviso" [titulo]="t.sinCuentas">{{ t.sinCuentasExplica }}</ap-alerta> }
      @else if (!r.sePuedeAsumir) { <p class="suave">{{ t.sinCuentaDePerdida }}</p> }
      @if (hayPasos()) { <ap-boton variante="secundario" (pulsado)="paso().abrir()">{{ t.registrar }}</ap-boton> }
    }
    @if (decide()) { <ap-reclamos-de-la-restitucion [reversoId]="r.reversoId" /> }
    <ap-registrar-paso [restitucion]="r" (hecho)="registrado.emit()" />
  `,
  styleUrl: '../asientos/enlace.css',
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); padding: var(--s4); min-width: 0; border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    .cabeza { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: var(--s2); }
    h2, h3, p { margin: 0; }
    h2 { font: var(--t-titulo-3); color: var(--text); }
    h3 { font: var(--t-cuerpo); font-weight: 600; color: var(--text); }
    small, dt, .suave { color: var(--text-2); font: var(--t-cuerpo-chico); }
    dl, ol { display: grid; gap: var(--s2); margin: 0; padding: 0; }
    ol { gap: var(--s4); list-style: none; }
    li { padding-block-start: var(--s3); border-block-start: var(--borde-fino) solid var(--border); }
    dd { margin: 0; overflow-wrap: anywhere; }
    ap-boton, .enlace { justify-self: start; }
  `,
})
export class TarjetaDeRestitucion {
  readonly restitucion = input.required<Restitucion>()
  readonly autorizar = output<ActoDeRestitucion>()
  readonly rechazar = output<ActoDeRestitucion>()
  readonly registrado = output<void>()
  protected readonly t = textosRestituciones
  private readonly sesion = inject(Sesion)
  protected readonly paso = viewChild.required(RegistrarPaso)
  protected readonly decide = computed(() => this.sesion.puede('RESTITUCION_AUTORIZAR'))
  protected readonly opera = computed(() => this.sesion.puede('TESORERIA_OPERAR'))
  protected readonly leeElLibro = computed(() => this.sesion.puede('CONTABILIDAD_LIBRO_LEER'))
  protected readonly hayPasos = computed(() => pasosPosibles(this.restitucion()).length > 0)
  protected readonly antiguedad = computed(() => this.t.antiguedad(diasSinAviso(this.restitucion().desde, Date.now())))
  protected readonly situacion = computed(() => {
    const r = this.restitucion()
    const s = this.t.situaciones
    if (r.cerrada) return s.cerrada
    if (pendienteDe(r)) return s.espera
    return r.acuerdoAlDia ? s.alDia : s.abierta
  })
  protected readonly corregible = (a: ActoDeRestitucion) => seCorrige(this.restitucion(), a)
}
