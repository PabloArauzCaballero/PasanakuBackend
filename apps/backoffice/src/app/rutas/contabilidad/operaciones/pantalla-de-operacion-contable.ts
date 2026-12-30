import { ChangeDetectionStrategy, Component, computed, effect, inject, input, untracked } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { CodigoCopiable } from '@aportaya/ui/codigo-copiable/codigo-copiable'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { libroContable, type MovimientoContable, type OperacionContable } from '../dominio/cu192-libro'
import { PedirReverso } from '../devoluciones/pedir-reverso'
import { crearFicha } from '../dominio/ficha-por-id'
import { CLASES, nombreDelTipo, SITUACION_CONTABLE, textosDelLibro } from '../textos-del-libro'

const T = textosDelLibro.operacion
const COLUMNAS: Columna<MovimientoContable>[] = [
  { clave: 'tipo', titulo: T.columnas.tipo },
  { clave: 'ocurridoEn', titulo: T.columnas.ocurridoEn },
  { clave: 'importe', titulo: T.columnas.importe, numerica: true },
  { clave: 'situacion', titulo: T.columnas.situacion },
]

/**
 * CU-192 · una operación vista desde el libro. Es el acceso directo desde cualquier pantalla que solo conoce el identificador de
 * su operación, y la vuelta desde el asiento. Si no hay asiento lo dice y explica por qué: nunca inventa uno.
 */
@Component({
  selector: 'ap-pantalla-de-operacion-contable',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, CabeceraDePagina, ChipEstado, CodigoCopiable, Esqueleto, EstadoDeError, EstadoVacio, Fecha, Monto, PedirReverso, RouterLink, TablaDeDatos],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina [eyebrow]="seccion" [titulo]="titulo()" [descripcion]="t.proposito">
        <a acciones class="enlace" routerLink="/contabilidad/asientos">{{ volver }}</a>
      </ap-cabecera-de-pagina>
      @switch (ficha.estado()) {
        @case ('cargando') { <ap-esqueleto [lineas]="4" [etiqueta]="t.cargando" /> }
        @case ('noEsta') { <ap-estado-vacio [titulo]="t.noValida" [explicacion]="t.noValidaAyuda" /> }
        @case ('sinAcceso') { <ap-estado-vacio motivo="porPermiso" titulo="No tenés acceso a esto." [explicacion]="denegado" /> }
        @case ('error') { <ap-estado-de-error [titulo]="t.error" [mensaje]="ficha.error()?.mensaje" [trazaId]="ficha.error()?.trazaId" (reintentar)="cargar()" /> }
        @default {
          @if (ficha.vista(); as o) {
            <ap-alerta [tono]="situaciones[o.situacion]!.tono === 'neutro' ? 'info' : situaciones[o.situacion]!.tono" [titulo]="situaciones[o.situacion]!.texto">{{ explicacion(o) }}</ap-alerta>
            <div class="linea">
              @if (o.asiento; as a) { <a class="enlace" [routerLink]="['/contabilidad/asientos', a.asientoId]">{{ t.verAsiento(a.numero) }}</a> }
              @if (propia(); as p) { <a class="enlace" [routerLink]="p.ruta">{{ p.texto }}</a> }
            </div>
            @if (o.reverso; as r) { <ap-pedir-reverso [pedido]="r" /> }
            <p class="linea">{{ t.identificador }}: <ap-codigo-copiable [valor]="o.operacionId" [nombre]="t.identificador" /></p>
            @if (o.movimientos.length > 0) {
              <h2>{{ t.movimientos }}</h2>
              <ap-tabla-de-datos [titulo]="t.movimientos" [tituloVisible]="false" [columnas]="columnas" [filas]="o.movimientos" [identidad]="identidad">
                <ng-template #celda let-m let-columna="columna">
                  @switch (columna.clave) {
                    @case ('tipo') { {{ nombre(m.tipo) }} }
                    @case ('ocurridoEn') { <ap-fecha [iso]="m.ocurridoEn" /> }
                    @case ('importe') { <ap-monto [monto]="m.importe.monto" [moneda]="m.importe.moneda" [etiqueta]="columna.titulo" /> }
                    @default {
                      @if (m.asiento) { <a class="enlace" [routerLink]="['/contabilidad/asientos', m.asiento.asientoId]">{{ t.verAsiento(m.asiento.numero) }}</a> }
                      @else { <ap-chip-estado [tono]="situaciones[m.situacion]!.tono">{{ situaciones[m.situacion]!.texto }}</ap-chip-estado> }
                    }
                  }
                </ng-template>
              </ap-tabla-de-datos>
            }
          }
        }
      }
    </section>
  `,
  styleUrl: '../asientos/enlace.css',
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .linea { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s4); margin: 0; }
    h2 { margin: 0; font: var(--t-cuerpo-fuerte); }
  `,
})
export class PantallaDeOperacionContable {
  readonly clase = input.required<string>()
  readonly operacionId = input.required<string>()
  protected readonly seccion = textosDelLibro.seccion
  protected readonly t = T
  protected readonly volver = textosDelLibro.asiento.volver
  protected readonly denegado = textosDelLibro.libro.denegado
  protected readonly situaciones = SITUACION_CONTABLE
  protected readonly columnas = COLUMNAS
  protected readonly nombre = nombreDelTipo
  protected readonly identidad = (m: MovimientoContable) => m.transaccionId
  protected readonly titulo = computed(() => CLASES[this.clase()] ?? 'Operación')
  protected readonly ficha = crearFicha<OperacionContable>()
  private readonly libro = libroContable()
  private readonly sesion = inject(Sesion)
  /** La pantalla propia de la operación, solo si existe y la sesión la puede abrir: un enlace que rebota confunde. */
  protected readonly propia = computed(() => {
    if (this.clase() === 'RECARGA' && this.sesion.puede('ver:operacion') && this.sesion.puede('RECARGA_VER')) return { ruta: `/operacion/recargas/${this.operacionId()}`, texto: T.abrirRecarga }
    if (this.clase() === 'ENTREGA' && this.sesion.puede('ver:operacion') && (this.sesion.puede('AUDITORIA_LEER') || this.sesion.puede('ENTREGA_EJECUTAR'))) return { ruta: '/operacion/desembolsos', texto: T.abrirDesembolsos }
    return null
  })

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
    effect(() => {
      this.clase()
      this.operacionId()
      untracked(() => this.cargar())
    })
  }

  protected cargar(): void {
    void this.ficha.cargar(() => this.libro.operacion(this.clase(), this.operacionId()))
  }

  protected explicacion(o: OperacionContable): string {
    return o.clase === 'ENTREGA' && o.situacion === 'SIN_MOVIMIENTO' ? this.t.entregaSinAsiento : this.t.explicacion[o.situacion]!
  }
}
