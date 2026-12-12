import { ChangeDetectionStrategy, Component, resource } from '@angular/core'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { operacionesDePlantillas, type EstadoDeLaMensajeria } from '../dominio/cu80-cu83-mensajeria'
import { EstadoDeCanales } from './estado-de-canales'
import { textosMensajeria } from './textos-mensajeria'

const t = textosMensajeria.estado

/**
 * L11 · Contenedor del estado real de la mensajería (`consultarEstadoDeLaMensajeria`, `GET /notificaciones/estado`),
 * en lugar del «no disponible» de antes. Resuelve cargando, con datos, vacío (sin canales) y error con reintento.
 */
@Component({
  selector: 'ap-panel-de-estado-de-mensajeria',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [EstadoDeCanales, EstadoDePantalla],
  template: `
    <section class="panel" aria-labelledby="estado-mensajeria-titulo">
      <h2 id="estado-mensajeria-titulo">{{ t.titulo }}</h2>
      <ap-estado-de-pantalla [recurso]="estado" [vacio]="sinCanales" [mensajeVacio]="t.vacio" [explicacionVacio]="t.vacioAyuda" [etiquetaDeCarga]="t.cargando" (reintentar)="estado.reload()">
        @if (estado.hasValue()) { <ap-estado-de-canales [estado]="estado.value()!" /> }
      </ap-estado-de-pantalla>
    </section>
  `,
  styles: `
    :host { display: block; min-width: 0; }
    .panel { display: grid; gap: var(--s3); min-width: 0; padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); box-shadow: var(--sombra-1); }
    h2 { margin: 0; font: var(--t-titulo-2); letter-spacing: var(--t-titulo-2-track); color: var(--text); }
  `,
})
export class PanelDeEstadoDeMensajeria {
  protected readonly t = t
  private readonly operaciones = operacionesDePlantillas()
  protected readonly estado = resource({ loader: () => this.operaciones.estado() })
  protected readonly sinCanales = (e: EstadoDeLaMensajeria | undefined) => !e || e.canales.length === 0
}
