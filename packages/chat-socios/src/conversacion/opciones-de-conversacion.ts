import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Interruptor } from '@aportaya/ui/interruptor/interruptor'
import { ListaDeOpciones, type Opcion } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { SILENCIOS, type Conversacion, type Silencio } from '../dominio/modelo'

/**
 * Opciones de la conversación abierta (CU-156): bloquear o desbloquear, silenciar y apagar el
 * «visto». Presentacional: emite la intención; el contenedor confirma el bloqueo y llama al servidor.
 * Un bloqueo puesto por el cliente no se ofrece levantar (solo lo levanta quien lo puso).
 */
@Component({
  selector: 'ap-chat-opciones-de-conversacion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Interruptor, ListaDeOpciones],
  template: `
    @let c = conversacion();
    <div class="opciones">
      <ap-lista-de-opciones class="silencio" etiqueta="Notificaciones" [compacta]="true" [opciones]="silencios" [valor]="c.silencio?.silencio ?? 'NINGUNO'" (valorChange)="silenciar.emit($any($event))" [deshabilitado]="ocupado()" />
      <ap-interruptor [activo]="!(c.silencio?.vistoDesactivado ?? false)" (activoChange)="visto.emit(!$event)" [deshabilitado]="ocupado()">Avisar al cliente cuando leo</ap-interruptor>
      @if (c.bloqueadaPorMi) {
        <ap-boton variante="secundario" tamano="sm" icono="candado" [cargando]="ocupado()" (pulsado)="bloquear.emit(false)">Desbloquear</ap-boton>
      } @else if (!c.bloqueadaPorElOtroLado) {
        <ap-boton variante="peligro" tamano="sm" icono="prohibido" [cargando]="ocupado()" (pulsado)="bloquear.emit(true)">Bloquear</ap-boton>
      }
    </div>
    @if (resumen(); as r) { <p class="resumen">{{ r }}</p> }
  `,
  styles: `
    :host { display: block; }
    .opciones { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s4); }
    .silencio { min-width: calc(var(--s7) * 3); }
    .resumen { margin: var(--s1) 0 0; font: var(--t-ayuda); color: var(--text-2); }
  `,
})
export class OpcionesDeConversacion {
  protected readonly silencios: Opcion[] = SILENCIOS.map((s) => ({ valor: s.valor, texto: s.texto }))

  readonly conversacion = input.required<Conversacion>()
  readonly ocupado = input(false)
  readonly bloquear = output<boolean>()
  readonly silenciar = output<Silencio>()
  /** `true` = apagar el visto (`vistoDesactivado`). */
  readonly visto = output<boolean>()

  protected readonly resumen = computed(() => {
    const c = this.conversacion()
    if (c.bloqueadaPorElOtroLado) return 'El cliente bloqueó esta conversación.'
    if (c.bloqueadaPorMi) return 'Bloqueaste esta conversación: el cliente no puede escribirte.'
    return null
  })
}
