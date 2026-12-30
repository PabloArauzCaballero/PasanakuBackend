import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import { Tarjeta } from '@aportaya/ui/tarjeta/tarjeta'
import type { Propuesta, Reclamo } from '../dominio/cu161-tickets'
import { RECLAMOS, textosDeSoporte } from '../textos'

/**
 * CU-162 · El reclamo de un negocio que entregó y no recibió el código: qué dice, cuánto hay retenido, hasta cuándo puede
 * contestar el cliente y las dos salidas. El servidor vuelve a exigir cada condición; acá solo se explica cuál falta.
 */
@Component({
  selector: 'ap-reclamo-de-entrega',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, ChipEstado, Fecha, Monto, Tarjeta],
  template: `
    @let r = reclamo();
    <ap-tarjeta [titulo]="t.titulo">
      <div class="contenido">
        <ap-chip-estado [tono]="vista().tono">{{ vista().texto }}</ap-chip-estado>
        <dl>
          <div><dt>{{ t.retenido }}</dt><dd><ap-monto [monto]="r.monto" [moneda]="r.moneda" [etiqueta]="t.retenido" /></dd></div>
          <div><dt>{{ t.dice }}</dt><dd class="dicho">{{ r.motivo }}</dd></div>
          @if (r.respondidoEn; as cuando) { <div><dt>{{ t.contesto }}</dt><dd><ap-fecha [iso]="cuando" /></dd></div> }
          @else if (abierto()) { <div><dt>{{ t.hasta }}</dt><dd><ap-fecha [iso]="r.venceRespuestaEn" /></dd></div> }
          @if (r.terminadoEn; as fin) { <div><dt>{{ t.termino }}</dt><dd><ap-fecha [iso]="fin" /></dd></div> }
        </dl>
        @if (abierto()) {
          @if (propuesta(); as p) {
            <ap-alerta tono="aviso">{{ t.propuesta[p.resolucion] }} {{ t.falta }}</ap-alerta>
            <p class="dicho">{{ p.motivo }}</p>
            @if (puedeConfirmar() && !p.esMia) {
              <div class="acciones">
                <ap-boton (pulsado)="decidir.emit('CONFIRMAR')">{{ t.confirmar }}</ap-boton>
                <ap-boton (pulsado)="decidir.emit('RECHAZAR')">{{ t.rechazar }}</ap-boton>
              </div>
            } @else { <p class="suave">{{ t.confirma }}</p> }
          } @else if (esMio()) {
            @if (enPlazo()) { <ap-alerta tono="info">{{ t.enPlazo }}</ap-alerta> }
            <div class="acciones">
              <ap-boton [deshabilitado]="enPlazo()" (pulsado)="decidir.emit('NEGOCIO')">{{ t.negocio }}</ap-boton>
              <ap-boton (pulsado)="decidir.emit('CLIENTE')">{{ t.cliente }}</ap-boton>
            </div>
          } @else { <p class="suave">{{ t.sinTomar }}</p> }
          <p class="suave">{{ t.nadaSeMueve }}</p>
        }
      </div>
    </ap-tarjeta>
  `,
  styles: `
    .contenido { display: grid; gap: var(--s4); justify-items: start; }
    dl { display: grid; gap: var(--s3); margin: 0; justify-self: stretch; }
    dt { color: var(--text-2); font: var(--t-cuerpo-chico); }
    dd { margin: 0; overflow-wrap: anywhere; }
    .dicho { white-space: pre-line; }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
    .suave { margin: 0; color: var(--text-2); }
  `,
})
export class ReclamoDeEntrega {
  protected readonly t = textosDeSoporte.reclamo
  readonly reclamo = input.required<Reclamo>()
  readonly esMio = input(false)
  readonly ahora = input.required<number>()
  readonly propuesta = input<Propuesta | undefined>(undefined)
  readonly puedeConfirmar = input(false)
  readonly decidir = output<'NEGOCIO' | 'CLIENTE' | 'CONFIRMAR' | 'RECHAZAR'>()
  protected readonly abierto = computed(() => this.reclamo().estado === 'ESPERANDO_CLIENTE' || this.reclamo().estado === 'EN_REVISION')
  /** No se decide contra alguien a quien no se escuchó: ni contestó ni se le pasó el plazo. */
  protected readonly enPlazo = computed(() => this.reclamo().estado === 'ESPERANDO_CLIENTE' && this.ahora() <= Date.parse(this.reclamo().venceRespuestaEn))
  protected readonly vista = computed(() => {
    const r = this.reclamo()
    return r.resolucion ? RECLAMOS[r.resolucion] : RECLAMOS[r.estado]
  })
}
