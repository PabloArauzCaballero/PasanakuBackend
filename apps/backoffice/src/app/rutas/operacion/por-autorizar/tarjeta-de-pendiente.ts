import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { Acordeon } from '@aportaya/ui/acordeon/acordeon'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { CodigoCopiable } from '@aportaya/ui/codigo-copiable/codigo-copiable'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import { montoComoSeVe } from '../comun/como-se-ve'
import { esMia, type Pendiente } from './dominio/pendientes'
import { textosPorAutorizar } from './textos'

/** Una solicitud: qué se devuelve, por qué, quién lo pidió y qué se puede hacer. No decide nada: avisa lo que se tocó. */
@Component({
  selector: 'ap-tarjeta-de-pendiente',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Acordeon, Alerta, Boton, ChipEstado, CodigoCopiable, Fecha, Monto],
  template: `
    @let p = pendiente();
    <div class="cabeza">
      <h3>@if (p.monto; as m) { <ap-monto [monto]="m" [moneda]="p.moneda!" /> } @else { {{ p.titulo }} }</h3>
      <span>{{ p.motivo }}</span>
    </div>
    @if (p.detalle) { <p class="detalle">{{ p.detalle }}</p> }
    @if (p.cambio; as c) { <dl class="cambio"><div><dt>{{ t.antes }}</dt><dd>{{ c.antes }}</dd></div><div><dt>{{ t.despues }}</dt><dd>{{ c.despues }}</dd></div></dl> }
    @if (p.reclamo; as r) {
      @if (r.sinDato) {
        <p class="suave">{{ t.reclamo.sinDato }}</p>
      } @else {
        <p class="plazo">
          <span>{{ r.abierto ? t.reclamo.limite : t.reclamo.contestado }}</span>
          <ap-fecha [iso]="r.limiteVigente" />
          @if (r.abierto) { <ap-chip-estado [tono]="vencido() ? 'error' : r.porVencer ? 'aviso' : 'ok'">{{ vencido() ? t.reclamo.vencido : r.porVencer ? t.reclamo.porVencer : t.reclamo.enPlazo }}</ap-chip-estado> }
        </p>
      }
    }
    <dl>
      <div><dt>{{ t.pidio }}</dt><dd>@if (mia()) { {{ t.vos }} } @else if (p.solicitadoPor; as quien) { <ap-codigo-copiable [valor]="quien" nombre="identificador de quien lo pidió" /> } @else { {{ t.sinSolicitante }} }</dd></div>
      <div><dt>{{ t.cuando }}</dt><dd><ap-fecha [iso]="p.solicitadoEn" /></dd></div>
      @if (p.sobre; as s) { <div><dt>{{ s.nombre }}</dt><dd><ap-codigo-copiable [valor]="s.id" [nombre]="'identificador: ' + s.nombre" /></dd></div> }
      @for (d of p.datos; track d.nombre) { <div><dt>{{ d.nombre }}</dt><dd>@if (d.id; as id) { <ap-codigo-copiable [valor]="id" [nombre]="'identificador: ' + d.nombre" /> } @else { {{ d.texto }} }</dd></div> }
      @for (c of p.cifras; track c.nombre) { <div><dt>{{ c.nombre }}</dt><dd><ap-monto [monto]="c.monto" [moneda]="p.moneda!" /></dd></div> }
    </dl>
    @if (p.asiento; as lineas) {
      @if (lineas.length) {
        <ap-acordeon [titulo]="t.asiento">
          <table>
            <thead><tr><th scope="col">{{ t.tabla.cuenta }}</th><th scope="col" class="num">{{ t.tabla.debe }}</th><th scope="col" class="num">{{ t.tabla.haber }}</th></tr></thead>
            <tbody>@for (l of lineas; track $index) { <tr><td>{{ l.cuentaCodigo }} · {{ l.cuentaNombre }}</td><td class="num">{{ importe(l.debe) }}</td><td class="num">{{ importe(l.haber) }}</td></tr> }</tbody>
          </table>
        </ap-acordeon>
      } @else { <p class="suave">{{ t.sinAsiento }}</p> }
    }
    @if (p.dejaRestitucion) { <ap-alerta tono="aviso">{{ t.restitucion }}</ap-alerta> }
    @if (p.impedimento; as i) { <ap-alerta tono="info">{{ t.impedimentos[i] }}</ap-alerta> }
    @if (error(); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
    <div class="acciones">
      @if (!p.impedimento) { <ap-boton variante="primario" [cargando]="ocupado()" (pulsado)="autorizar.emit()">{{ t.autorizar }}</ap-boton> }
      @if (rechazable()) { <ap-boton variante="fantasma" [deshabilitado]="ocupado()" (pulsado)="rechazar.emit()">{{ mia() ? t.retirar : t.rechazar }}</ap-boton> }
    </div>
  `,
  styles: `
    :host { display: grid; gap: var(--s3); padding: var(--s4); min-width: 0; border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    .cabeza { display: flex; flex-wrap: wrap; align-items: baseline; justify-content: space-between; gap: var(--s2); }
    h3, p { margin: 0; }
    h3 { font: var(--t-titulo-3); color: var(--text); }
    .detalle, dd { overflow-wrap: anywhere; }
    .plazo { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); color: var(--text); }
    .suave, dt, .cabeza span { color: var(--text-2); }
    .cambio { padding: var(--s3); border-radius: var(--r-lg); background: var(--surface-2); }
    dl { display: grid; gap: var(--s2); margin: 0; }
    dl > div { display: grid; grid-template-columns: minmax(0, 2fr) minmax(0, 3fr); gap: var(--s2); align-items: center; }
    dt { font: var(--t-cuerpo-chico); }
    dd { margin: 0; }
    table { width: 100%; border-collapse: collapse; font: var(--t-cuerpo-chico); }
    th, td { padding: var(--s2) var(--s1); text-align: start; vertical-align: top; border-block-end: var(--borde-fino) solid var(--border); overflow-wrap: anywhere; }
    .num { text-align: end; font-variant-numeric: tabular-nums; white-space: nowrap; }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
  `,
})
export class TarjetaDePendiente {
  readonly pendiente = input.required<Pendiente>()
  readonly ocupado = input(false)
  readonly error = input<string>()
  readonly autorizar = output<void>()
  readonly rechazar = output<void>()
  protected readonly t = textosPorAutorizar
  /** Con el formato de los demás importes; el lado que va en cero queda vacío, como en un asiento. */
  protected readonly importe = (monto: string) => (monto === '0.00' ? '' : montoComoSeVe({ monto, moneda: this.pendiente().moneda! }))
  protected readonly mia = computed(() => esMia(this.pendiente()))
  protected readonly vencido = computed(() => {
    const r = this.pendiente().reclamo
    return !!r && !r.sinDato && Date.parse(r.limiteVigente) < Date.now()
  })
  /** Retirar el pedido propio, solo donde el servidor lo acepta. */
  readonly conRetiro = input(true)
  /** Con parte en la operación tampoco se rechaza la de otro: el servidor lo vuelve a exigir. */
  protected readonly rechazable = computed(() => this.pendiente().impedimento !== 'TENES_PARTE' && (this.conRetiro() || !this.mia()))
}
