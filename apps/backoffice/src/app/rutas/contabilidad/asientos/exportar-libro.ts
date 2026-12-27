import { ChangeDetectionStrategy, Component, input, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Tooltip } from '@aportaya/ui/tooltip/tooltip'
import { libroContable, type Filtros } from '../dominio/cu192-libro'
import { guardarArchivo } from '../estados/guardar-archivo'
import { errorLeido } from '../listado/paginas-por-numero'
import { textosDelLibro } from '../textos-del-libro'

type Resultado = { tono: 'ok' | 'error'; mensaje: string; hash?: string | null; traza?: string }

/** CU-193 · se lleva lo filtrado. El archivo lo arma el servidor; esta pieza lo guarda y dice cómo salió. */
@Component({
  selector: 'ap-exportar-libro',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Tooltip],
  template: `
    <ap-tooltip [texto]="t.ayuda"><ap-boton icono="descargar" [cargando]="enCurso()" (pulsado)="exportar()">{{ t.accion }}</ap-boton></ap-tooltip>
    @if (resultado(); as r) {
      <ap-alerta [tono]="r.tono">
        {{ r.mensaje }}
        @if (r.hash) { <span class="huella">{{ t.huella }}: <code>{{ r.hash }}</code></span> }
        @if (r.traza) { <span class="huella">Código de seguimiento: <code>{{ r.traza }}</code></span> }
      </ap-alerta>
    }
  `,
  styles: `
    :host { display: flex; flex-direction: column; align-items: flex-start; gap: var(--s2); min-width: 0; }
    .huella { display: block; margin-top: var(--s1); overflow-wrap: anywhere; font: var(--t-cuerpo-chico); }
    code { font-family: var(--mono); }
  `,
})
export class ExportarLibro {
  readonly filtros = input.required<Filtros>()
  protected readonly t = textosDelLibro.exportar
  protected readonly enCurso = signal(false)
  protected readonly resultado = signal<Resultado | null>(null)
  private readonly libro = libroContable()

  protected async exportar(): Promise<void> {
    if (this.enCurso()) return
    this.enCurso.set(true)
    this.resultado.set(null)
    try {
      const { archivo, hash } = await this.libro.exportar(this.filtros())
      const guardado = guardarArchivo(archivo, `libro-de-asientos-${hash?.slice(0, 8) ?? 'sin-huella'}.csv`)
      this.resultado.set(guardado ? { tono: 'ok', mensaje: this.t.listo, hash } : { tono: 'error', mensaje: this.t.noSePudo })
    } catch (e) {
      const error = errorLeido(e)
      // La respuesta es un archivo y el código del error no se puede leer: con las fechas ya validadas, un 422 es el tope.
      this.resultado.set({ tono: 'error', mensaje: error.estado === 422 ? this.t.demasiado : error.mensaje, traza: error.trazaId })
    } finally {
      this.enCurso.set(false)
    }
  }
}
