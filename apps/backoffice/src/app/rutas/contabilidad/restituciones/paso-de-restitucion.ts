import { ChangeDetectionStrategy, Component, computed, inject, input, output } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { CodigoCopiable } from '@aportaya/ui/codigo-copiable/codigo-copiable'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import { Sesion } from '../../../nucleo/sesion'
import { type ActoDeRestitucion } from '../dominio/cu245-restituciones'
import { textosRestituciones } from './textos'

/** Un paso ya pedido: qué fue, con qué constancia, quiénes y su asiento. No decide nada: avisa lo que se tocó. */
@Component({
  selector: 'ap-paso-de-restitucion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, ChipEstado, CodigoCopiable, Fecha, Monto, RouterLink],
  template: `
    @let a = acto();
    <div class="cabeza">
      <strong>{{ t.tipos[a.tipo] }}</strong>
      <ap-monto [monto]="a.importe.monto" [moneda]="a.importe.moneda" />
      <ap-chip-estado [tono]="t.estados[a.estado].tono">{{ t.estados[a.estado].texto }}</ap-chip-estado>
    </div>
    <dl>
      <div><dt>{{ t.motivo }}</dt><dd>{{ a.motivo }}</dd></div>
      <div><dt>{{ t.constancia }}</dt><dd>{{ a.comprobante }}</dd></div>
      @if (a.recibidoEn) { <div><dt>{{ t.recibido }}</dt><dd>{{ dia(a.recibidoEn) }}</dd></div> }
      @if (a.cuotas.length) {
        <div><dt>{{ t.cuotas }}</dt><dd><ul>@for (c of a.cuotas; track $index) { <li>{{ dia(c.venceEn) }}: <ap-monto [monto]="c.monto" [moneda]="a.importe.moneda" /></li> }</ul>{{ t.tolerancia(a.toleranciaDias ?? 0) }}</dd></div>
      }
      <div><dt>{{ t.pidio }}</dt><dd>@if (mia()) { {{ t.vos }} } @else { <ap-codigo-copiable [valor]="a.solicitadoPor" nombre="identificador de quien lo registró" /> } <ap-fecha [iso]="a.solicitadoEn" /></dd></div>
      @if (a.resueltoPor; as quien) { <div><dt>{{ t.resolvio }}</dt><dd><ap-codigo-copiable [valor]="quien" nombre="identificador de quien lo resolvió" /> @if (a.resueltoEn) { <ap-fecha [iso]="a.resueltoEn" /> }</dd></div> }
      @if (a.motivoRechazo) { <div><dt>{{ t.porQueNo }}</dt><dd>{{ a.motivoRechazo }}</dd></div> }
    </dl>
    <div class="acciones">
      @if (a.asientoId; as asiento) { @if (leeElLibro()) { <a class="enlace" [routerLink]="['/contabilidad/asientos', asiento]">{{ t.asiento }}</a> } }
      @if (a.estado === 'SOLICITADO') {
        @if (mia()) {
          @if (opera()) { <span>{{ t.esperaOtra }}</span> <ap-boton variante="fantasma" (pulsado)="rechazar.emit()">{{ t.retirar }}</ap-boton> }
        } @else if (aprueba()) {
          <ap-boton variante="primario" (pulsado)="autorizar.emit()">{{ t.autorizar }}</ap-boton>
          <ap-boton variante="fantasma" (pulsado)="rechazar.emit()">{{ t.rechazar }}</ap-boton>
        }
      }
      @if (opera() && corregible()) { <ap-boton variante="fantasma" (pulsado)="corregir.emit()">{{ t.corregir }}</ap-boton> }
    </div>
  `,
  styleUrl: '../asientos/enlace.css',
  styles: `
    :host { display: grid; gap: var(--s2); min-width: 0; }
    .cabeza, .acciones { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s3); }
    dl { display: grid; gap: var(--s2); margin: 0; }
    dl > div { display: grid; grid-template-columns: minmax(0, 2fr) minmax(0, 5fr); gap: var(--s2); }
    dt, .acciones span { color: var(--text-2); font: var(--t-cuerpo-chico); }
    dd { position: relative; margin: 0; min-width: 0; overflow-wrap: anywhere; }
    ul { margin: 0; padding: 0; list-style: none; }
  `,
})
export class PasoDeRestitucion {
  readonly acto = input.required<ActoDeRestitucion>()
  readonly corregible = input(false)
  readonly autorizar = output<void>()
  readonly rechazar = output<void>()
  readonly corregir = output<void>()
  protected readonly t = textosRestituciones
  private readonly sesion = inject(Sesion)
  protected readonly mia = computed(() => this.acto().solicitadoPor === this.sesion.sujeto())
  /** Ocultarlo no protege nada: el servidor exige lo mismo. */
  protected readonly opera = computed(() => this.sesion.puede('TESORERIA_OPERAR'))
  protected readonly aprueba = computed(() => this.sesion.puede(this.acto().tipo === 'ASUMIDA' ? 'RESTITUCION_ASUMIR' : 'RESTITUCION_AUTORIZAR'))
  protected readonly leeElLibro = computed(() => this.sesion.puede('CONTABILIDAD_LIBRO_LEER'))
  /** Un día sin hora: pasarlo por una fecha con zona lo correría uno para atrás. */
  protected readonly dia = (iso: string) => iso.split('-').reverse().join('/')
}
