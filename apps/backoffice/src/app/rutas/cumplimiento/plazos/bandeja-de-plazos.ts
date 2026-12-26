import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { Sesion } from '../../../nucleo/sesion'
import { tieneAlguno } from '../compartido/acceso'
import { crearBandeja } from '../compartido/bandeja-por-cursor'
import { ListadoDeBandeja } from '../compartido/listado-de-bandeja'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { cuantoFalta, plazosDeCumplimiento, type PlazoPendiente } from '../dominio/cu06-plazos'
import { textosPlazos as T } from './textos'

const COLUMNAS: Columna<PlazoPendiente>[] = [
  { clave: 'tipo', titulo: T.columnas.tipo },
  { clave: 'referencia', titulo: T.columnas.referencia },
  { clave: 'venceEl', titulo: T.columnas.venceEl },
  { clave: 'situacion', titulo: T.columnas.situacion },
]
const detalle = (p: PlazoPendiente) => (p.tipo === 'ALERTA_SIN_ANALISTA' ? `Severidad ${(T.severidades[p.referencia ?? ''] ?? p.referencia ?? '').toLowerCase()}` : p.referencia ?? '—')

/** CU-06 · todo lo que Cumplimiento tiene con fecha, lo más vencido primero (R-UIF-24). No dice de quién es. */
@Component({
  selector: 'ap-bandeja-de-plazos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, ChipEstado, Fecha, ListadoDeBandeja, MarcoDeCumplimiento, RouterLink],
  template: `
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="t.proposito" icono="reloj">
      @if (totales(); as x) {
        @if (x.vencidos + x.porVencer > 0) { <ap-alerta [tono]="x.vencidos > 0 ? 'error' : 'aviso'">{{ t.resumen(x.vencidos, x.porVencer) }}</ap-alerta> }
        @if (x.sinPlazo > 0) { <ap-alerta tono="info">{{ t.sinDefinir }}</ap-alerta> }
      }
      <ap-listado-de-bandeja [titulo]="t.tabla" [columnas]="COLUMNAS" [bandeja]="bandeja" [identidad]="identidad" nombreDeRegistros="plazos" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [ayudaDeBusqueda]="t.ayuda">
        <ng-template #celda let-p let-columna="columna">
          @switch (columna.clave) {
            @case ('tipo') {
              <span class="que">{{ t.tipos[tipo(p)].texto }}
                @if (destino(p); as d) { <a [routerLink]="d.ruta">{{ d.ir }}</a> } @else if (!t.tipos[tipo(p)].ruta) { <small>{{ t.sinPantalla }}</small> }
              </span>
            }
            @case ('referencia') { {{ detalle(p) }} }
            @case ('venceEl') { @if (p.venceEl) { <ap-fecha [iso]="p.venceEl" [conHora]="false" /> } @else { — } }
            @case ('situacion') { @let s = cuantoFalta(p); <ap-chip-estado [tono]="s.tono">{{ s.texto }}</ap-chip-estado> }
          }
        </ng-template>
      </ap-listado-de-bandeja>
    </ap-marco-de-cumplimiento>
  `,
  styles: `
    .que { display: grid; gap: var(--s1); }
    .que a { display: inline-flex; align-items: center; min-height: var(--area-tactil); width: fit-content; color: var(--brand-texto); font-weight: 600; }
    .que a:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .que small { color: var(--text-2); }
  `,
})
export class BandejaDePlazos {
  private readonly sesion = inject(Sesion)
  private readonly plazos = plazosDeCumplimiento()
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly detalle = detalle
  protected readonly cuantoFalta = (p: PlazoPendiente) => cuantoFalta(p)
  protected readonly totales = this.plazos.totales
  protected readonly bandeja = crearBandeja<PlazoPendiente>({
    cargador: this.plazos.cargador,
    camposDeBusqueda: [(p) => T.tipos[p.tipo].texto, detalle, (p) => cuantoFalta(p).texto],
  })
  protected readonly identidad = (p: PlazoPendiente) => p.referenciaId
  protected readonly tipo = (p: PlazoPendiente) => p.tipo

  /** El enlace a donde se atiende, solo si esta sesión lo puede abrir. */
  protected destino(p: PlazoPendiente) {
    const d = T.tipos[p.tipo]
    return d.ruta && tieneAlguno(this.sesion, d.codigos ?? []) ? d : null
  }
}
