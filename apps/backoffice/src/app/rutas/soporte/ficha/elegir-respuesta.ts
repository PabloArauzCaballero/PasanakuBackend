import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { CampoBusqueda } from '@aportaya/ui/campo-busqueda/campo-busqueda'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import type { Categoria } from '../dominio/cu161-tickets'
import { buscarRespuestas, respuestasDelEquipo } from '../dominio/respuestas'
import { textosDeSoporte } from '../textos'

/**
 * Elegir una respuesta guardada para el borrador. **No envía nada**: el texto queda en la caja para que el operador lo
 * adapte a esta persona antes de mandarlo.
 */
@Component({
  selector: 'ap-elegir-respuesta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CampoBusqueda, Dialogo, ErrorDeEnvio, Esqueleto, GrupoRadio],
  template: `
    <ap-boton variante="fantasma" tamano="sm" icono="documento" (pulsado)="abrir()">{{ t.usar }}</ap-boton>
    <ap-dialogo [titulo]="t.elegir" [textoDeConfirmar]="t.ponerEnBorrador" [(abierto)]="abierto" [confirmarDeshabilitado]="!elegida()" (confirmar)="usar()" (cancelar)="abierto.set(false)">
      <div class="campos">
        @if (r.error(); as e) { <ap-error-de-envio [error]="e" /> <ap-boton (pulsado)="r.cargar()">{{ t.reintentar }}</ap-boton> }
        @else if (r.cargando()) { <ap-esqueleto forma="lineas" [lineas]="4" [etiqueta]="t.cargando" /> }
        @else if (!r.todas().length) { <p>{{ t.sinNinguna }}</p> }
        @else {
          <ap-campo-busqueda [etiqueta]="t.buscar" [(valor)]="buscado" />
          @if (opciones().length) { <ap-grupo-radio variante="tarjetas" [etiqueta]="t.cuantas(opciones().length)" [opciones]="opciones()" [(elegido)]="elegidaId" /> }
          @else { <p role="status">{{ t.sinResultados }}</p> }
        }
      </div>
    </ap-dialogo>
  `,
  styles: `.campos { display: grid; gap: var(--s4); } p { margin: 0; }`,
})
export class ElegirRespuesta {
  protected readonly t = textosDeSoporte.respuestas
  /** El tema del ticket: sus respuestas van primero. */
  readonly tema = input<Categoria>()
  readonly elegido = output<string>()
  protected readonly r = respuestasDelEquipo()
  protected readonly abierto = signal(false)
  protected readonly buscado = signal('')
  protected readonly elegidaId = signal('')
  private readonly halladas = computed(() => buscarRespuestas(this.r.todas(), this.buscado(), this.tema()))
  protected readonly opciones = computed(() => this.halladas().map((x) => ({ valor: x.respuestaId, texto: x.titulo, detalle: x.texto })))
  /** Solo cuenta si sigue a la vista: buscar otra cosa no deja elegida una que ya no se ve. */
  protected readonly elegida = computed(() => this.halladas().find((x) => x.respuestaId === this.elegidaId()))

  protected abrir(): void {
    this.buscado.set('')
    this.elegidaId.set('')
    this.abierto.set(true)
    void this.r.cargar()
  }

  protected usar(): void {
    const r = this.elegida()
    if (!r) return
    this.elegido.emit(r.texto)
    this.abierto.set(false)
  }
}
