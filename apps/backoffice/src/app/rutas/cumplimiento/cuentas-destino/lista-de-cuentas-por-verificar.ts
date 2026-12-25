import { ChangeDetectionStrategy, Component, output } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { crearListadoPorCursor } from '../../operacion/comun/listado-por-cursor'
import { ListadoPorCursorVista } from '../../operacion/comun/listado-por-cursor-vista'
import { pedidorDeCuentasPorVerificar, type CuentaPorVerificar } from './dominio/cuentas-por-verificar'
import { textosCuentasPorVerificar as T } from './textos'

const C = T.columnas
const estadoDe = (r: CuentaPorVerificar) => T.estados[r.estado]
const bancoDe = (r: CuentaPorVerificar) => `${r.entidadFinanciera} · ${T.tipos[r.tipoCuenta]} · ${r.moneda}`
const motivoDe = (r: CuentaPorVerificar) => (r.motivoNoPuedeDecidir ? T.noPuede[r.motivoNoPuedeDecidir] : '')
/** Tres columnas y la de acción: con seis, a 768 px el estado quedaba cortado y el banco se partía palabra por palabra. */
const COLUMNAS: Columna<CuentaPorVerificar>[] = [
  { clave: 'titularNombre', titulo: C.titularNombre },
  { clave: 'numeroEnmascarado', titulo: C.cuenta },
  { clave: 'enEsperaDesde', titulo: C.enEsperaDesde },
]

/**
 * CU-18 · la cola de cuentas destino, en el orden del servidor (la que más espera primero). Trae nombres de personas: no
 * se descarga. En la cuenta que esta persona no puede decidir (es suya o ella la rechazó) no hay botón: dice por qué.
 */
@Component({
  selector: 'ap-lista-de-cuentas-por-verificar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, ChipEstado, Fecha, Icono, ListadoPorCursorVista],
  template: `
    <ap-listado-por-cursor [titulo]="t.titulo" [columnas]="COLUMNAS" [fuente]="l" [exportables]="[]" [identidad]="identidad" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [textoDenegado]="t.denegado" nombreDeRegistros="cuentas" nombreDeRegistro="cuenta">
      <ng-template #celda let-r let-columna="columna">
        @switch (columna.clave) {
          @case ('titularNombre') { <span class="apilado"><strong>{{ r.titularNombre }}</strong><ap-chip-estado [tono]="r.estado === 'EN_REVISION' ? 'aviso' : 'info'">{{ estadoDe(r) }}</ap-chip-estado></span> }
          @case ('numeroEnmascarado') { <span class="apilado"><code>{{ r.numeroEnmascarado }}</code><span class="tenue">{{ bancoDe(r) }}</span></span> }
          @case ('enEsperaDesde') { @if (r.enEsperaDesde) { <ap-fecha [iso]="r.enEsperaDesde" /> } @else { {{ t.sinFecha }} } }
        }
      </ng-template>
      <ng-template #acciones let-r>
        @if (r.motivoNoPuedeDecidir) {
          <span class="motivo">{{ motivoDe(r) }}</span>
        } @else {
          <ap-acciones-de-fila [fila]="t.cuentaDe(r.titularNombre)">
            <button type="button" apAccionDeFila [attr.aria-label]="t.decidir + ' ' + t.cuentaDe(r.titularNombre)" (click)="decidir.emit(r)"><ap-icono nombre="verificado" tamano="s4" /><span>{{ t.decidir }}</span></button>
          </ap-acciones-de-fila>
        }
      </ng-template>
    </ap-listado-por-cursor>
  `,
  styles: `
    .apilado { display: inline-grid; gap: var(--s1); justify-items: start; }
    .motivo { display: inline-block; max-width: 24ch; white-space: normal; }
    .tenue, .motivo { color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class ListaDeCuentasPorVerificar {
  readonly decidir = output<CuentaPorVerificar>()
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly estadoDe = estadoDe
  protected readonly bancoDe = bancoDe
  protected readonly motivoDe = motivoDe
  protected readonly identidad = (r: CuentaPorVerificar) => r.cuentaId
  protected readonly l = crearListadoPorCursor({
    pedir: pedidorDeCuentasPorVerificar(),
    camposDeBusqueda: ['titularNombre', bancoDe, 'numeroEnmascarado', estadoDe],
    filtrosLocales: [{ nombre: 'estado', etiqueta: C.estado, valor: estadoDe }],
  })
}
