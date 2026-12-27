import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { libroContable, type Filtros } from '../dominio/cu192-libro'
import { guardarArchivo } from '../estados/guardar-archivo'
import { errorLeido } from '../listado/paginas-por-numero'

type Cual = 'sumas-y-saldos' | 'mayor'
type Resultado = { tono: 'ok' | 'error'; mensaje: string; hash?: string | null; traza?: string }

const TEXTOS = {
  titulo: 'Reportes del período',
  sumas: 'Sumas y saldos',
  mayor: 'Mayor de la cuenta',
  faltanFechas: 'Para descargarlos, filtrá con «Desde» y «Hasta».',
  faltaCuenta: 'El mayor es de una cuenta: filtrá además por su código.',
  listo: 'Archivo descargado.',
  huella: 'Huella del archivo',
  noSePudo: 'El navegador no pudo guardar el archivo.',
  rechazado: 'No se pudo armar el reporte: revisá el código de la cuenta o acortá el período.',
} as const

/** CU-193 · sumas y saldos y mayor de una cuenta con los días filtrados. Los arma y los suma el servidor. */
@Component({
  selector: 'ap-reportes-del-libro',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton],
  template: `
    <section [attr.aria-label]="t.titulo">
      <div class="botones">
        <ap-boton variante="secundario" icono="descargar" [deshabilitado]="!conFechas()" [cargando]="enCurso() === 'sumas-y-saldos'" (pulsado)="bajar('sumas-y-saldos')">{{ t.sumas }}</ap-boton>
        <ap-boton variante="secundario" icono="descargar" [deshabilitado]="!conFechas() || !filtros()['cuentaCodigo']" [cargando]="enCurso() === 'mayor'" (pulsado)="bajar('mayor')">{{ t.mayor }}</ap-boton>
      </div>
      @if (!conFechas()) { <p>{{ t.faltanFechas }}</p> } @else if (!filtros()['cuentaCodigo']) { <p>{{ t.faltaCuenta }}</p> }
      @if (resultado(); as r) {
        <ap-alerta [tono]="r.tono">
          {{ r.mensaje }}
          @if (r.hash) { <span class="huella">{{ t.huella }}: <code>{{ r.hash }}</code></span> }
          @if (r.traza) { <span class="huella">Código de seguimiento: <code>{{ r.traza }}</code></span> }
        </ap-alerta>
      }
    </section>
  `,
  styles: `
    section { display: flex; flex-direction: column; align-items: flex-start; gap: var(--s2); min-width: 0; }
    .botones { display: flex; flex-wrap: wrap; gap: var(--s3); }
    p { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
    .huella { display: block; margin-top: var(--s1); overflow-wrap: anywhere; font: var(--t-cuerpo-chico); }
    code { font-family: var(--mono); }
  `,
})
export class ReportesDelLibro {
  readonly filtros = input.required<Filtros>()
  protected readonly t = TEXTOS
  protected readonly conFechas = computed(() => !!this.filtros()['desde'] && !!this.filtros()['hasta'])
  protected readonly enCurso = signal<Cual | null>(null)
  protected readonly resultado = signal<Resultado | null>(null)
  private readonly libro = libroContable()

  protected async bajar(cual: Cual): Promise<void> {
    const { desde, hasta, cuentaCodigo } = this.filtros()
    if (this.enCurso() || !desde || !hasta) return
    this.enCurso.set(cual)
    this.resultado.set(null)
    try {
      const { archivo, hash } = await this.libro.reporte(cual, cual === 'mayor' ? { desde, hasta, cuentaCodigo: cuentaCodigo ?? '' } : { desde, hasta })
      const guardado = guardarArchivo(archivo, `${cual}-${hash?.slice(0, 8) ?? 'sin-huella'}.csv`)
      this.resultado.set(guardado ? { tono: 'ok', mensaje: this.t.listo, hash } : { tono: 'error', mensaje: this.t.noSePudo })
    } catch (e) {
      const error = errorLeido(e)
      this.resultado.set({ tono: 'error', mensaje: error.estado === 422 ? this.t.rechazado : error.mensaje, traza: error.trazaId })
    } finally {
      this.enCurso.set(null)
    }
  }
}
