import { ChangeDetectionStrategy, Component, input, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Tarjeta } from '@aportaya/ui/tarjeta/tarjeta'
import { NOTA_MAXIMA, type Evento, type Nota } from '../dominio/cu161-tickets'
import { textoDelEvento, textosDeSoporte } from '../textos'
import { Redactor } from './redactor'

/** CU-161 · Lo que la persona nunca ve: las notas del equipo y el historial. Separado del hilo a propósito. */
@Component({
  selector: 'ap-panel-interno',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Fecha, Redactor, Tarjeta],
  template: `
    <ap-tarjeta [titulo]="n.titulo">
      <ap-alerta tono="aviso">{{ n.aviso }}</ap-alerta>
      @if (puedeAnotar()) { <ap-redactor-de-soporte [etiqueta]="n.etiqueta" [textoDelBoton]="n.guardar" [falta]="n.falta" [maximo]="maximo" variante="secundario" [enviar]="anotar()" /> }
      @if (notas().length === 0) { <p class="suave">{{ n.vacio }}</p> }
      <ul>
        @for (x of notas(); track x.notaId) {
          <li><p class="suave">{{ x.esMia ? 'Vos' : x.autor.alias }} · <ap-fecha [iso]="x.creadaEn" /></p><p class="texto">{{ x.texto }}</p></li>
        }
      </ul>
    </ap-tarjeta>
    <ap-tarjeta [titulo]="h.titulo">
      <ol>
        @for (e of historial(); track e.version) {
          <li>
            <p>{{ linea(e) }}</p>
            @if (e.motivo) { <p class="texto">«{{ e.motivo }}»</p> }
            <p class="suave">{{ quien(e) }} · <ap-fecha [iso]="e.ocurridoEn" /></p>
          </li>
        }
      </ol>
      @if (hayMas()) { <ap-boton variante="fantasma" tamano="sm" (pulsado)="mas.emit()">{{ h.mas }}</ap-boton> }
    </ap-tarjeta>
  `,
  styles: `
    :host { display: grid; gap: var(--s4); min-width: 0; }
    ap-redactor-de-soporte { margin-block: var(--s3); }
    ul, ol { display: grid; gap: var(--s3); margin: 0; padding: 0; list-style: none; }
    li { padding-block-start: var(--s3); border-block-start: var(--borde-fino) solid var(--border); }
    p { margin: 0; }
    .suave { color: var(--text-2); font: var(--t-cuerpo-chico); }
    .texto { white-space: pre-wrap; overflow-wrap: anywhere; }
  `,
})
export class PanelInterno {
  protected readonly n = textosDeSoporte.notas
  protected readonly h = textosDeSoporte.historial
  protected readonly maximo = NOTA_MAXIMA
  protected readonly linea = textoDelEvento
  readonly notas = input.required<readonly Nota[]>()
  readonly historial = input.required<readonly Evento[]>()
  readonly hayMas = input(false)
  readonly puedeAnotar = input(true)
  readonly anotar = input.required<(texto: string, idCliente: string) => Promise<unknown>>()
  readonly mas = output<void>()
  protected quien = (e: Evento): string => (e.porLaPersona ? this.h.persona : e.actor ? (e.actor.soyYo ? 'Vos' : e.actor.alias) : this.h.sistema)
}
