import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import type { TareaDeReclamo } from '../dominio/cu52-tareas'
import { textosDeTareas } from './textos-de-tareas'

/** Una tarea: de qué reclamo, qué se rechazó, hasta cuándo hay y qué se puede hacer. No decide: avisa lo que se tocó. */
@Component({
  selector: 'ap-tarjeta-de-tarea',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, ChipEstado, Fecha],
  template: `
    @let x = tarea();
    <div class="cabeza">
      <h3>{{ t.reclamo(x.codigo) }}</h3>
      <ap-chip-estado [tono]="x.urgente ? 'error' : 'info'">{{ x.urgente ? t.urgente : t.noUrgente }}</ap-chip-estado>
    </div>
    <p>{{ x.retirada ? t.retirada[x.origen] : t.origen[x.origen] }}</p>
    <dl>
      <div><dt>{{ t.porQueSePidio }}</dt><dd>{{ t.motivos[x.motivo] ?? x.motivo }}</dd></div>
      <div><dt>{{ t.rechazada }}</dt><dd><ap-fecha [iso]="x.rechazadaEn" /></dd></div>
      <div><dt>{{ t.limite }}</dt><dd class="limite"><ap-fecha [iso]="x.venceEn" /><ap-chip-estado [tono]="vencida() ? 'error' : 'ok'">{{ vencida() ? t.vencida : t.enPlazo }}</ap-chip-estado></dd></div>
    </dl>
    @if (error(); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
    @if (x.laRechazaste) {
      <p class="suave">{{ t.laRechazaste }}</p>
    } @else if (x.laTenes) {
      <p class="suave">{{ t.laTenesVos }}</p>
      <div><ap-boton variante="primario" (pulsado)="cerrar.emit()">{{ t.cerrar }}</ap-boton></div>
    } @else {
      @if (x.estado === 'TOMADA') { <p class="suave">{{ t.tomadaPorOtra }}</p> }
      <!-- Una vencida se le puede sacar a quien no la resolvió; si el servidor no deja, lo dice. -->
      @if (x.estado === 'PENDIENTE' || vencida()) { <div><ap-boton variante="primario" [cargando]="ocupado()" (pulsado)="tomar.emit()">{{ t.tomar }}</ap-boton></div> }
    }
  `,
  styles: `
    :host { display: grid; align-content: start; gap: var(--s3); padding: var(--s4); min-width: 0; border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    .cabeza { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: var(--s2); }
    h3, p { margin: 0; }
    h3 { font: var(--t-titulo-3); color: var(--text); overflow-wrap: anywhere; }
    .suave, dt { color: var(--text-2); }
    dl { display: grid; gap: var(--s2); margin: 0; }
    dl > div { display: grid; grid-template-columns: minmax(0, 2fr) minmax(0, 3fr); gap: var(--s2); align-items: center; }
    dt { font: var(--t-cuerpo-chico); }
    dd { margin: 0; overflow-wrap: anywhere; }
    .limite { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); }
  `,
})
export class TarjetaDeTarea {
  readonly tarea = input.required<TareaDeReclamo>()
  readonly ocupado = input(false)
  readonly error = input<string>()
  readonly tomar = output<void>()
  readonly cerrar = output<void>()
  protected readonly t = textosDeTareas
  protected readonly vencida = computed(() => Date.parse(this.tarea().venceEn) < Date.now())
}
