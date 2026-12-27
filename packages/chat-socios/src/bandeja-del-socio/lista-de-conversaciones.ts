import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { Avatar } from '@aportaya/ui/avatar/avatar'
import { Boton } from '@aportaya/ui/boton/boton'
import { Icono } from '@aportaya/ui/icono/icono'
import type { Carpeta, Conversacion } from '../dominio/modelo'
import { cuando, textoDeNoLeidos, vistaPrevia } from './formato'

/**
 * Lista de conversaciones de la bandeja (CU-155). Cada fila abre la conversación y tiene su propio
 * «Mover a…» — un botón con ícono (el texto tapaba el nombre del cliente), no un arrastre: se usa igual con teclado, mouse o lector (regla 95.4).
 * Presentacional: recibe las conversaciones ya filtradas y emite la intención.
 */
@Component({
  selector: 'ap-chat-lista-de-conversaciones',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Avatar, Boton, Icono],
  template: `
    <ul class="lista" [attr.aria-label]="etiqueta()">
      @for (c of conversaciones(); track c.conversacionId) {
        <li [class.elegida]="c.conversacionId === elegida()" [class.sin-leer]="c.noLeidos > 0">
          <button type="button" class="abrir" [attr.aria-current]="c.conversacionId === elegida() ? 'true' : null" (click)="abrir.emit(c.conversacionId)">
            <ap-avatar [nombre]="c.nombreCliente" tamano="md" />
            <span class="cuerpo">
              <span class="linea">
                <span class="nombre">{{ c.nombreCliente }}</span>
                <span class="hora">{{ cuando(c.ultimoMensajeEn) }}</span>
              </span>
              <span class="linea">
                <span class="previa">{{ vistaPrevia(c.ultimoMensaje) }}</span>
                @if (c.noLeidos > 0) { <span class="contador"><span aria-hidden="true">{{ c.noLeidos }}</span><span class="sr">{{ textoDeNoLeidos(c.noLeidos) }}</span></span> }
              </span>
              <span class="marcas">
                @if (nombreDeCarpeta(c); as carpeta) { <span class="marca"><ap-icono nombre="carpeta" tamano="s4" />{{ carpeta }}</span> }
                @if (c.bloqueadaPorMi || c.bloqueadaPorElOtroLado) { <span class="marca"><ap-icono nombre="candado" tamano="s4" />Bloqueada</span> }
                @if (c.silencio && c.silencio.silencio !== 'NINGUNO') { <span class="marca"><ap-icono nombre="campana" tamano="s4" />Silenciada</span> }
              </span>
            </span>
          </button>
          <ap-boton variante="fantasma" tamano="sm" icono="carpeta" title="Mover a otra carpeta" (pulsado)="mover.emit(c)"><span class="sr">Mover la conversación con {{ c.nombreCliente }} a otra carpeta</span></ap-boton>
        </li>
      }
    </ul>
  `,
  styles: `
    :host { display: block; min-width: 0; }
    .lista { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; }
    li { display: flex; align-items: center; gap: var(--s1); padding: var(--s1) var(--s2) var(--s1) 0; border-bottom: var(--borde-fino) solid var(--border); }
    li.elegida { background: var(--surface-2); }
    .abrir { flex: 1; min-width: 0; display: flex; align-items: flex-start; gap: var(--s3); padding: var(--s2); border: 0; border-radius: var(--r-md); background: transparent; color: var(--text); font: var(--t-cuerpo); text-align: start; cursor: pointer; }
    .abrir:hover { background: var(--surface-2); }
    .abrir:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: calc(var(--borde-desfase) * -1); }
    .cuerpo { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: var(--s1); }
    .linea { display: flex; align-items: baseline; gap: var(--s2); min-width: 0; }
    .nombre { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font: var(--t-cuerpo-fuerte); }
    .hora { flex: none; font: var(--t-ayuda); color: var(--text-3); }
    .previa { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font: var(--t-cuerpo-chico); color: var(--text-2); }
    .sin-leer .previa { color: var(--text); font: var(--t-cuerpo-fuerte); }
    .contador { flex: none; min-width: var(--s5); padding: 0 var(--s1); border-radius: var(--r-pill); background: var(--accent); color: var(--accent-ink); font: var(--t-etiqueta); text-align: center; }
    .marcas { display: flex; flex-wrap: wrap; gap: var(--s2); }
    .marcas:empty { display: none; }
    .marca { display: inline-flex; align-items: center; gap: var(--s1); font: var(--t-ayuda); color: var(--text-3); }
    .sr { position: absolute; width: var(--borde-fino); height: var(--borde-fino); margin: calc(var(--borde-fino) * -1); overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
  `,
})
export class ListaDeConversaciones {
  protected readonly cuando = cuando
  protected readonly vistaPrevia = vistaPrevia
  protected readonly textoDeNoLeidos = textoDeNoLeidos

  readonly conversaciones = input.required<readonly Conversacion[]>()
  readonly carpetas = input<readonly Carpeta[]>([])
  readonly elegida = input<string | null>(null)
  readonly etiqueta = input('Conversaciones')

  readonly abrir = output<string>()
  readonly mover = output<Conversacion>()

  private readonly nombres = computed(() => new Map(this.carpetas().map((c) => [c.carpetaId, c.nombre])))
  protected nombreDeCarpeta(c: Conversacion): string | undefined {
    return c.carpetaId ? this.nombres().get(c.carpetaId) : undefined
  }
}
