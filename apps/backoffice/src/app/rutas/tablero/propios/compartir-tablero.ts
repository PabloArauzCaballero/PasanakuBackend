import { ChangeDetectionStrategy, Component, computed, inject, input, linkedSignal, model, output, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { Casilla } from '@aportaya/ui/casilla/casilla'
import { ErrorDeEnvio, type ErrorParaVista } from '@aportaya/ui/error-de-envio/error-de-envio'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import type { Tablero } from 'clientes/angular/auditoria'
import { AREAS, noLosVe, soloParaEl, type Area, type Borrador } from './armado'
import { errorParaVista, recursoDisponibles, TablerosPropios } from '../dominio/tableros-propios'
import { textosPropios } from './textos'

/** CU-241 · con qué áreas se comparte. Dice ANTES de elegir qué indicadores no ve cada una; con alguno, esa área no se puede marcar. */
@Component({
  selector: 'ap-compartir-tablero',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CajonLateral, Casilla, ErrorDeEnvio, EstadoDePantalla],
  template: `
    <ap-cajon-lateral [titulo]="t.titulo" [(abierto)]="abierto">
      <p>{{ t.explicacion }}</p>
      <ap-estado-de-pantalla [recurso]="disponibles" [mensajeVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [etiquetaDeCarga]="t.cargando" (reintentar)="disponibles.reload()">
        <ul>
          @for (a of areas(); track a.area) {
            <li [attr.data-area]="a.area">
              <ap-casilla [marcada]="elegidas().has(a.area)" [deshabilitada]="a.noVe.length > 0 && !elegidas().has(a.area)" (marcadaChange)="marcar(a.area, $event)">{{ a.nombre }}</ap-casilla>
              <p class="detalle">{{ !a.noVe.length ? t.todos : a.copia ? t.faltan(a.noVe) : t.ninguno }}</p>
              @if (a.noVe.length && a.copia; as copia) {
                <ap-boton variante="fantasma" tamano="sm" icono="copiar" [deshabilitado]="guardando()" (pulsado)="copiarSinEsas(a.area, copia)">{{ t.copiar }}<span class="oculto">&nbsp;para {{ a.nombre }}</span></ap-boton>
              }
            </li>
          }
        </ul>
      </ap-estado-de-pantalla>
      <ap-error-de-envio [error]="error()" />
      <ap-boton acciones variante="fantasma" (pulsado)="abierto.set(false)">{{ t.cancelar }}</ap-boton>
      <ap-boton acciones variante="primario" icono="guardar" [cargando]="guardando()" [deshabilitado]="guardando() || !disponibles.hasValue()" (pulsado)="guardar()">{{ guardando() ? t.guardando : t.guardar }}</ap-boton>
    </ap-cajon-lateral>
  `,
  styles: `
    p { margin: 0 0 var(--s4); color: var(--text-2); }
    ul { list-style: none; margin: 0; padding: 0; display: grid; gap: var(--s4); }
    .oculto { position: absolute; width: var(--borde-fino); height: var(--borde-fino); overflow: hidden; clip: rect(0 0 0 0); }
    li { position: relative; display: grid; justify-items: start; gap: var(--s2); }
    .detalle { margin: 0; overflow-wrap: anywhere; }
  `,
})
export class CompartirTablero {
  protected readonly t = textosPropios.compartir
  readonly tablero = input.required<Tablero>()
  readonly abierto = model(false)
  readonly guardado = output<Tablero>()
  /** La copia que esa área sí ve entera: quien aloja la abre, y desde ahí se comparte. */
  readonly copiado = output<Tablero>()
  private readonly intento = crypto.randomUUID()
  private readonly remoto = inject(TablerosPropios)
  protected readonly disponibles = recursoDisponibles()
  /** Al cerrar sin guardar vuelve a lo que estaba. */
  protected readonly elegidas = linkedSignal<ReadonlySet<Area>>(() => {
    this.abierto()
    return new Set(this.tablero().areas)
  })
  protected readonly areas = computed(() => {
    const items = this.disponibles.hasValue() ? this.disponibles.value().items : []
    return (Object.keys(AREAS) as Area[]).map((area) => ({ area, nombre: AREAS[area], noVe: noLosVe(area, this.tablero(), items), copia: soloParaEl(area, this.tablero(), items) }))
  })
  protected readonly guardando = signal(false)
  protected readonly error = signal<ErrorParaVista | null>(null)

  protected marcar(area: Area, si: boolean): void {
    this.elegidas.update((antes) => {
      const ahora = new Set(antes)
      if (si) ahora.add(area)
      else ahora.delete(area)
      return ahora
    })
  }

  protected guardar(): Promise<void> {
    return this.hacer(async () => this.guardado.emit(await this.remoto.compartir(this.tablero(), [...this.elegidas()])))
  }

  /** No comparte sola: primero se ve cómo quedó. */
  protected copiarSinEsas(area: Area, copia: Borrador): Promise<void> {
    return this.hacer(async () => this.copiado.emit(await this.remoto.crear(copia, `${this.intento}-${this.tablero().id}-${area}-${this.tablero().version}`)))
  }

  private async hacer(que: () => Promise<void>): Promise<void> {
    if (this.guardando()) return
    this.guardando.set(true)
    this.error.set(null)
    try {
      await que()
      this.abierto.set(false)
    } catch (e) {
      this.error.set(errorParaVista(e))
    } finally {
      this.guardando.set(false)
    }
  }
}
