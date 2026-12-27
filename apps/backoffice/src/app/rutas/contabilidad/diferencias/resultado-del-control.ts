import { ChangeDetectionStrategy, Component, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { crearLecturaDelControl, type ControlContable, type ResultadoDeComparacion } from '../dominio/cu230-diferencias'
import { leerError } from '../listado/listado-por-cursor'
import { nombreDeLaClave, textosDeDiferencias } from './textos-de-diferencias'

const t = textosDeDiferencias

type Estado = { tipo: 'cargando' } | { tipo: 'error'; mensaje: string; trazaId?: string } | { tipo: 'listo'; control: ControlContable | null }

const COLUMNAS: Columna<ResultadoDeComparacion>[] = [
  { clave: 'clave', titulo: 'Qué se comparó' },
  { clave: 'segunLibro', titulo: 'Según el libro', numerica: true },
  { clave: 'segunOrigen', titulo: 'Según el otro lado', numerica: true },
  { clave: 'resultado', titulo: 'Resultado' },
]

/** CU-230 · el último control. «Sin dato» se dice con palabras y nunca se cuenta como igual. */
@Component({
  selector: 'ap-resultado-del-control',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, ChipEstado, Esqueleto, EstadoDeError, EstadoVacio, Fecha, Monto, TablaDeDatos],
  template: `
    <h2>{{ t.ultimoControl }}</h2>
    @switch (estado().tipo) {
      @case ('cargando') { <ap-esqueleto [lineas]="6" [etiqueta]="t.cargando" /> }
      @case ('error') { <ap-estado-de-error titulo="No se pudo cargar el último control." [mensaje]="error().mensaje" [trazaId]="error().trazaId" (reintentar)="cargar()" /> }
      @default {
        @if (control(); as c) {
          <p class="cuando">Corrió el <ap-fecha [iso]="c.corridoEn" />.</p>
          @if (c.distintas > 0) { <ap-alerta tono="error">{{ t.hayDiferencias(c.distintas) }}</ap-alerta> }
          @else { <ap-alerta tono="ok">{{ t.todoIgual }}</ap-alerta> }
          @if (c.sinDato > 0) { <ap-alerta tono="aviso">{{ t.faltaComparar(c.sinDato) }}</ap-alerta> }
          <ap-tabla-de-datos [titulo]="t.ultimoControl" [tituloVisible]="false" [columnas]="COLUMNAS" [filas]="c.resultados" [identidad]="identidad">
            <ng-template #celda let-r let-columna="columna">
              @switch (columna.clave) {
                @case ('clave') { <span class="texto">{{ nombre(r) }} <small>{{ r.moneda }}</small></span> }
                @case ('segunLibro') { <ap-monto [monto]="r.segunLibro" [moneda]="r.moneda" etiqueta="Según el libro" /> }
                @case ('segunOrigen') {
                  @if (r.segunOrigen; as monto) { <ap-monto [monto]="monto" [moneda]="r.moneda" etiqueta="Según el otro lado" /> }
                  @else { <span class="falta">{{ t.sinDato }}</span> }
                }
                @default {
                  <ap-chip-estado [tono]="r.resultado === 'IGUAL' ? 'ok' : r.resultado === 'DISTINTO' ? 'error' : 'aviso'">{{ t.resultados[r.resultado] }}</ap-chip-estado>
                  @if (r.resultado === 'DISTINTO' && !r.confirmada) { <small class="espera">{{ t.esperandoSegunda }}</small> }
                }
              }
            </ng-template>
          </ap-tabla-de-datos>
          @if (c.comparaciones > c.resultados.length) { <p class="cuando">{{ t.soloLasPrimeras }}</p> }
        } @else {
          <ap-estado-vacio [titulo]="t.nuncaCorrio" [explicacion]="t.nuncaCorrioDetalle" />
        }
      }
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; }
    h2, .cuando { margin: 0; }
    h2 { font-size: 1.15em; }
    .cuando, .falta, small { color: var(--text-2); }
    .texto { display: inline-block; min-width: 9rem; white-space: normal; overflow-wrap: anywhere; }
    .espera { display: block; margin-top: var(--s1); white-space: normal; }
  `,
})
export class ResultadoDelControl {
  protected readonly t = t
  protected readonly COLUMNAS = COLUMNAS
  protected readonly identidad = (r: ResultadoDeComparacion) => `${r.comparacion}-${r.clave}-${r.moneda}`
  protected readonly nombre = (r: ResultadoDeComparacion) => nombreDeLaClave(r.comparacion, r.clave)
  protected readonly estado = signal<Estado>({ tipo: 'cargando' })
  private readonly leer = crearLecturaDelControl()

  constructor() {
    this.cargar()
  }

  protected control(): ControlContable | null {
    const e = this.estado()
    return e.tipo === 'listo' ? e.control : null
  }

  protected error(): { mensaje: string; trazaId?: string } {
    const e = this.estado()
    return e.tipo === 'error' ? e : { mensaje: '' }
  }

  cargar(): void {
    this.estado.set({ tipo: 'cargando' })
    this.leer().then(
      (control) => this.estado.set({ tipo: 'listo', control }),
      (e: unknown) => this.estado.set({ tipo: 'error', ...leerError(e) }),
    )
  }
}
