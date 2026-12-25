import { ChangeDetectionStrategy, Component, computed, effect, inject, linkedSignal, untracked } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Campo } from '@aportaya/ui/campo/campo'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { TablaDeAsientos } from '../asientos/tabla-de-asientos'
import { libroContable, type ControlContable } from '../dominio/cu192-libro'
import { crearFicha } from '../dominio/ficha-por-id'
import { esDia, filtrosEnLaUrl } from '../dominio/filtros-en-la-url'
import { EstadosDePaginas } from '../listado/estados-de-paginas'
import { crearPaginasPorNumero } from '../listado/paginas-por-numero'
import { textosDelLibro } from '../textos-del-libro'
import { EntregasSinAsiento } from './entregas-sin-asiento'
import { MovimientosPorRevisar } from './movimientos-por-revisar'
import { ResumenDelControl } from './resumen-del-control'

const DIAS_MAXIMOS = 366
const UN_DIA_MS = 86_400_000

/** `2026-02-10` como lo escribe una persona: 10/2/2026. Es un día del calendario, sin hora ni zona que lo corra. */
const diaLegible = (iso: string) => iso.split('-').map(Number).reverse().join('/')

/** CU-192 · el control: qué se movió sin asiento, qué asientos no cuadran y qué entregas pagadas no llegaron al libro. */
@Component({
  selector: 'ap-pantalla-de-control-contable',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CabeceraDePagina, Campo, EntregasSinAsiento, Esqueleto, EstadoDeError, EstadosDePaginas, EstadoVacio, MovimientosPorRevisar, ResumenDelControl, TablaDeAsientos],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina [eyebrow]="seccion" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <form role="search" [attr.aria-label]="t.filtros" (submit)="enviar($event)">
        <ap-campo [etiqueta]="f.desde" tipo="date" [(valor)]="desde" />
        <ap-campo [etiqueta]="f.hasta" tipo="date" [(valor)]="hasta" [error]="problema()" />
        <ap-boton tipo="submit" variante="secundario" [deshabilitado]="!!problema()">{{ t.revisar }}</ap-boton>
      </form>
      @switch (resumen.estado()) {
        @case ('cargando') { <ap-esqueleto [lineas]="4" [etiqueta]="t.cargando" /> }
        @case ('sinAcceso') { <ap-estado-vacio motivo="porPermiso" titulo="No tenés acceso a esto." [explicacion]="t.denegado" /> }
        @case ('hallada') {
          @if (resumen.vista(); as c) {
            <p class="periodo">{{ t.periodo(dia(c.desde), dia(c.hasta)) }}</p>
            <ap-resumen-del-control [control]="c" />
          }
        }
        @default { <ap-estado-de-error [titulo]="t.error" [mensaje]="resumen.error()?.mensaje" [trazaId]="resumen.error()?.trazaId" (reintentar)="cargar()" /> }
      }
      @if (resumen.estado() !== 'sinAcceso') {
        <ap-movimientos-por-revisar [periodo]="periodo.vigentes()" />
        <h2>{{ t.rotos.titulo }}</h2>
        <ap-estados-de-paginas [titulo]="t.rotos.titulo" [paginas]="rotos" [textoCargando]="t.rotos.cargando" [textoError]="t.rotos.error">
          <ap-tabla-de-asientos [titulo]="t.rotos.titulo" [filas]="rotos.filas()" />
          <ap-estado-vacio vacio [titulo]="t.rotos.vacio" [explicacion]="t.rotos.vacioAyuda" />
        </ap-estados-de-paginas>
        <ap-entregas-sin-asiento />
      }
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    form { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 11rem), 14rem)); gap: var(--s3); align-items: end; }
    h2 { margin: 0; font: var(--t-cuerpo-fuerte); }
    .periodo { margin: 0; color: var(--text-2); }
  `,
})
export class PantallaDeControlContable {
  protected readonly seccion = textosDelLibro.seccion
  protected readonly t = textosDelLibro.control
  protected readonly f = textosDelLibro.filtros
  protected readonly dia = diaLegible
  protected readonly periodo = filtrosEnLaUrl({ desde: esDia, hasta: esDia })
  protected readonly desde = linkedSignal(() => this.periodo.vigentes()['desde'] ?? '')
  protected readonly hasta = linkedSignal(() => this.periodo.vigentes()['hasta'] ?? '')
  protected readonly problema = computed(() => {
    const [desde, hasta] = [this.desde(), this.hasta()]
    if (!desde || !hasta) return undefined
    if (hasta < desde) return this.f.alReves
    return (Date.parse(hasta) - Date.parse(desde)) / UN_DIA_MS >= DIAS_MAXIMOS ? this.t.demasiadosDias : undefined
  })
  protected readonly resumen = crearFicha<ControlContable>()
  private readonly libro = libroContable()
  protected readonly rotos = crearPaginasPorNumero(this.libro.queNoCuadran, this.periodo.vigentes, 10)

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
    effect(() => {
      this.periodo.vigentes()
      untracked(() => this.cargar())
    })
  }

  protected cargar(): void {
    void this.resumen.cargar(() => this.libro.control(this.periodo.vigentes()))
  }

  protected enviar(evento: Event): void {
    evento.preventDefault()
    if (!this.problema()) this.periodo.aplicar({ desde: this.desde(), hasta: this.hasta() })
  }
}
