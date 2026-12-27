import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import type { Mensaje, Reaccion } from '../dominio/modelo'
import { cuando } from '../bandeja-del-socio/formato'
import { duracion, duracionEnPalabras, enlaceAMapa, estadoDeEntrega, reaccionesDe, textoDeAusente } from './formato-de-mensaje'
import { SelectorDeReacciones } from './selector-de-reacciones'

/**
 * Una burbuja de la conversación (CU-152, 154, 157): texto, foto, audio, ubicación, aviso del
 * sistema o el rastro de un mensaje que ya no se muestra. Presentacional: la URL temporal del
 * adjunto la resuelve el contenedor y la recibe ya hecha. Las acciones (reaccionar, borrar) viven detrás de
 * UN botón «Acciones» por mensaje, siempre visible (nada depende de pasar el mouse) y con `aria-expanded`:
 * así no hay un par de botones bajo cada burbuja y el registro (`role="log"`) no anuncia dos acciones con cada
 * mensaje nuevo (hallazgo 11 de R0). Es un `<button>` nativo porque `ap-boton` no expone `aria-expanded`.
 */
@Component({
  selector: 'ap-chat-burbuja',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, SelectorDeReacciones],
  host: { '[class.mia]': 'mensaje().esMio', '[class.sistema]': "mensaje().tipo === 'SISTEMA'" },
  template: `
    @let m = mensaje();
    <article class="globo" [attr.aria-label]="(m.tipo === 'SISTEMA' ? 'Aviso' : m.esMio ? 'Tu mensaje' : 'Mensaje de ' + autor()) + ', ' + hora()">
      @if (ausente(); as a) {
        <p class="ausente">{{ a }}</p>
      } @else {
        @switch (m.tipo) {
          @case ('IMAGEN') {
            @if (url() && !imagenRota()) {
              <img [src]="url()" [alt]="m.texto ? 'Foto: ' + m.texto : 'Foto enviada por ' + (m.esMio ? 'vos' : autor())" [attr.width]="m.adjunto?.ancho ?? null" [attr.height]="m.adjunto?.alto ?? null" loading="lazy" (error)="imagenRota.set(true)" />
            } @else {
              <p class="respaldo" role="img" [attr.aria-label]="sinFoto() ? 'La foto no se pudo mostrar' : 'Cargando la foto'">{{ sinFoto() ? 'La foto no se pudo mostrar. Volvé a abrir la conversación para reintentar.' : 'Cargando la foto…' }}</p>
            }
            @if (m.texto) { <p class="texto">{{ m.texto }}</p> }
          }
          @case ('INSTANTANEA') {
            <p class="respaldo">Foto de visualización única: se ve desde la app del cliente.</p>
          }
          @case ('AUDIO') {
            @if (url()) {
              <audio controls preload="none" [src]="url()" [attr.aria-label]="'Mensaje de voz de ' + duracionEnPalabras(m.adjunto?.duracionMs)"></audio>
            } @else {
              <p class="respaldo">{{ noLlego() ? 'El mensaje de voz no se pudo abrir. Volvé a abrir la conversación para reintentar.' : 'Cargando el mensaje de voz…' }}</p>
            }
            <p class="meta-audio">Mensaje de voz · {{ duracion(m.adjunto?.duracionMs) }}</p>
          }
          @case ('UBICACION') {
            @if (mapa(); as enlace) {
              <a class="mapa" [href]="enlace" target="_blank" rel="noopener noreferrer">Ver la ubicación en el mapa{{ m.ubicacion?.etiqueta ? ': ' + m.ubicacion.etiqueta : '' }}<span class="sr"> (se abre en otra pestaña)</span></a>
            } @else {
              <p class="respaldo">La ubicación compartida no es válida.</p>
            }
          }
          @default {
            <p class="texto">{{ m.texto }}</p>
          }
        }
      }
      <p class="pie">
        <span>{{ hora() }}</span>
        @if (entrega(); as e) { <span>· {{ e }}</span> }
      </p>
      @if (reacciones().length) {
        <ul class="reacciones" aria-label="Reacciones">
          @for (r of reacciones(); track r.simbolo) {
            <li [class.propia]="r.mia"><span aria-hidden="true">{{ r.simbolo }} {{ r.cantidad }}</span><span class="sr">{{ r.texto }}</span></li>
          }
        </ul>
      }
    </article>
    @if (accionable()) {
      <div class="acciones">
        <button type="button" class="disparador" [attr.aria-expanded]="abiertas()" (click)="alternarAcciones()"><span aria-hidden="true">Acciones</span><span class="sr">Acciones del mensaje de las {{ hora() }}</span></button>
        @if (abiertas()) {
          <ap-boton variante="fantasma" tamano="sm" [presionado]="eligiendo()" (pulsado)="eligiendo.set(!eligiendo())"><span aria-hidden="true">Reaccionar</span><span class="sr">Reaccionar al mensaje de las {{ hora() }}</span></ap-boton>
          <ap-boton variante="fantasma" tamano="sm" (pulsado)="borrar.emit(m)"><span aria-hidden="true">Borrar</span><span class="sr">Borrar el mensaje de las {{ hora() }}</span></ap-boton>
        }
      </div>
      @if (abiertas() && eligiendo()) {
        <ap-chat-selector-de-reacciones [actual]="miReaccion()" [autor]="m.esMio ? 'vos' : autor()" [deshabilitado]="bloqueada()" (elegir)="eligiendo.set(false); reaccionar.emit({ mensaje: m, reaccion: $event })" />
      }
    }
  `,
  styles: `
    :host { display: flex; flex-direction: column; align-items: flex-start; gap: var(--s1); max-width: min(100%, calc(var(--s7) * 8)); }
    :host(.mia) { align-self: flex-end; align-items: flex-end; }
    :host(.sistema) { align-self: center; align-items: center; }
    .globo { display: flex; flex-direction: column; gap: var(--s1); padding: var(--s2) var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface-2); color: var(--text); min-width: 0; }
    :host(.mia) .globo { background: var(--brand-bg); border-color: var(--brand-bg); color: var(--text); }
    :host(.sistema) .globo { background: transparent; border-style: dashed; }
    p { margin: 0; }
    .texto { font: var(--t-cuerpo); white-space: pre-wrap; overflow-wrap: anywhere; }
    .ausente, .respaldo { font: var(--t-cuerpo-chico); font-style: italic; color: var(--text-2); }
    img { display: block; max-width: 100%; height: auto; border-radius: var(--r-md); background: var(--surface); }
    audio { display: block; max-width: 100%; }
    .meta-audio { font: var(--t-ayuda); color: var(--text-2); }
    .mapa { font: var(--t-cuerpo); color: var(--brand-texto); text-decoration: underline; overflow-wrap: anywhere; }
    .mapa:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); border-radius: var(--r-sm); }
    .pie { display: flex; gap: var(--s1); font: var(--t-ayuda); color: var(--text-2); }
    :host(.mia) .pie { justify-content: flex-end; }
    .reacciones { list-style: none; display: flex; flex-wrap: wrap; gap: var(--s1); margin: 0; padding: 0; }
    .reacciones li { padding: 0 var(--s2); border: var(--borde-fino) solid var(--border); border-radius: var(--r-pill); background: var(--surface); font: var(--t-ayuda); }
    .reacciones li.propia { border-color: var(--accent); }
    .acciones { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s1); }
    .disparador { min-height: var(--area-tactil); padding: 0 var(--s2); border: 0; border-radius: var(--r-md); background: transparent; color: var(--text-2); font: var(--t-ayuda); cursor: pointer; }
    .disparador:hover, .disparador[aria-expanded='true'] { background: var(--surface-2); color: var(--text); }
    .disparador:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .sr { position: absolute; width: var(--borde-fino); height: var(--borde-fino); margin: calc(var(--borde-fino) * -1); overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
  `,
})
export class Burbuja {
  protected readonly duracion = duracion
  protected readonly duracionEnPalabras = duracionEnPalabras

  readonly mensaje = input.required<Mensaje>()
  readonly autor = input.required<string>()
  /** El servidor no lo entregó. */
  readonly noLlego = input(false)
  /** Dirección del adjunto, si ya llegó. */
  readonly url = input<string>()
  /** Conversación bloqueada: se puede borrar, no reaccionar (AP-CU154-02). */
  readonly bloqueada = input(false)

  readonly reaccionar = output<{ mensaje: Mensaje; reaccion: Reaccion | null }>()
  readonly borrar = output<Mensaje>()

  protected readonly abiertas = signal(false)
  protected readonly eligiendo = signal(false)

  protected alternarAcciones(): void {
    this.abiertas.update((a) => !a)
    if (!this.abiertas()) this.eligiendo.set(false)
  }
  protected readonly imagenRota = signal(false)
  protected readonly sinFoto = computed(() => this.imagenRota() || this.noLlego())
  protected readonly ausente = computed(() => textoDeAusente(this.mensaje()))
  protected readonly hora = computed(() => cuando(this.mensaje().enviadoEn))
  protected readonly entrega = computed(() => estadoDeEntrega(this.mensaje()))
  protected readonly mapa = computed(() => enlaceAMapa(this.mensaje().ubicacion))
  protected readonly reacciones = computed(() => reaccionesDe(this.mensaje()))
  protected readonly miReaccion = computed(() => this.mensaje().reacciones.find((r) => r.mia)?.reaccion ?? null)
  protected readonly accionable = computed(() => this.mensaje().estado === 'VISIBLE' && this.mensaje().tipo !== 'SISTEMA')
}
