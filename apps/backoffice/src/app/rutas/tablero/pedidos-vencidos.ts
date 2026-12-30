import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Boton } from '@aportaya/ui/boton/boton'
import { Icono } from '@aportaya/ui/icono/icono'
import { GATEWAY } from '../../nucleo/gateway'
import { textosTablero } from './textos'

/**
 * CU-45 · cuántos pedidos de autoridad vencieron sin respuesta: solo la cantidad. Se crea únicamente para quien tiene el
 * permiso de Cumplimiento (lo decide el tablero) y el servidor lo vuelve a exigir.
 */
@Component({
  selector: 'ap-pedidos-vencidos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Icono, RouterLink],
  template: `
    <section class="tarjeta" aria-labelledby="pedidos-vencidos">
      <h2 id="pedidos-vencidos"><ap-icono nombre="alerta" tamano="s5" />{{ t.titulo }}</h2>
      @if (conteo.error()) {
        <p role="alert">{{ t.error }}</p>
        <ap-boton variante="secundario" icono="recarga" (pulsado)="conteo.reload()">{{ t.reintentar }}</ap-boton>
      } @else if (conteo.hasValue()) {
        @if (conteo.value().cantidad > 0) {
          <p role="status"><strong class="cantidad">{{ conteo.value().cantidad }}</strong> {{ t.sinRespuesta }}</p>
          <a routerLink="/cumplimiento/uif/requerimientos">{{ t.abrir }}</a>
        } @else {
          <p role="status">{{ t.ninguno }}</p>
        }
      } @else {
        <p role="status">{{ t.cargando }}</p>
      }
    </section>
  `,
  styles: `
    .tarjeta { display: grid; gap: var(--s2); justify-items: start; padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    h2 { display: flex; align-items: center; gap: var(--s2); margin: 0; font-size: 1.15em; }
    p { margin: 0; }
    .cantidad { font-size: 1.5em; font-variant-numeric: tabular-nums; }
    a { display: inline-flex; align-items: center; min-height: var(--area-tactil); color: var(--brand-texto); font-weight: 600; }
    a:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class PedidosVencidos {
  protected readonly t = textosTablero.pedidosVencidos
  private readonly gateway = inject(GATEWAY)
  protected readonly conteo = httpResource<{ cantidad: number }>(() => `${this.gateway}/uif/requerimientos/vencidos`)
}
