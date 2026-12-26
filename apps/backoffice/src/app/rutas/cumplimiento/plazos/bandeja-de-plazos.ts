import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha, formatearDia } from '@aportaya/ui/fecha/fecha'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { Sesion } from '../../../nucleo/sesion'
import { tieneAlguno } from '../compartido/acceso'
import { crearBandeja } from '../compartido/bandeja-por-cursor'
import { ListadoDeBandeja } from '../compartido/listado-de-bandeja'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { cuantoFalta, plazosDeCumplimiento, type PlazoPendiente } from '../dominio/cu06-plazos'
import { RegistrarRevision, type RevisionRegistrada } from './registrar-revision'
import { textosPlazos as T } from './textos'
import { textosRevision } from './textos-revision'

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
  imports: [Alerta, Boton, ChipEstado, Fecha, ListadoDeBandeja, MarcoDeCumplimiento, RegistrarRevision, RouterLink],
  template: `
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="t.proposito" icono="reloj">
      @if (recibo(); as r) {
        <ap-alerta tono="ok">{{ rev.recibo(dia(r.salida.proximaEl), r.yaExistia) }}
          @if (r.salida.resultado === 'OBSERVADA') { {{ rev.sigue }} @if (veFichas) { <a [routerLink]="['/cumplimiento/participantes', r.usuarioId]">{{ rev.ficha }}</a> } }
        </ap-alerta>
      }
      @if (totales(); as x) {
        @if (x.vencidos + x.porVencer > 0) { <ap-alerta [tono]="x.vencidos > 0 ? 'error' : 'aviso'">{{ t.resumen(x.vencidos, x.porVencer) }}</ap-alerta> }
        @if (x.sinPlazo > 0) { <ap-alerta tono="info">{{ t.sinDefinir }}</ap-alerta> }
      }
      <ap-listado-de-bandeja [titulo]="t.tabla" [columnas]="COLUMNAS" [bandeja]="bandeja" [identidad]="identidad" nombreDeRegistros="plazos" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [ayudaDeBusqueda]="t.ayuda">
        <ng-template #celda let-p let-columna="columna">
          @switch (columna.clave) {
            @case ('tipo') {
              <span class="que">{{ t.tipos[tipo(p)].texto }}
                @if (tipo(p) === 'REVISION_CONOCIMIENTO') { <ap-boton variante="secundario" tamano="sm" (pulsado)="revisando.set(p.referenciaId)">{{ rev.registrar }}</ap-boton> }
                @else if (destino(p); as d) { <a [routerLink]="d.ruta">{{ d.ir }}</a> }
              </span>
            }
            @case ('referencia') { {{ detalle(p) }} }
            @case ('venceEl') { @if (p.venceEl) { <ap-fecha [iso]="p.venceEl" [conHora]="false" /> } @else { — } }
            @case ('situacion') { @let s = cuantoFalta(p); <ap-chip-estado [tono]="s.tono">{{ s.texto }}</ap-chip-estado> }
          }
        </ng-template>
      </ap-listado-de-bandeja>
    </ap-marco-de-cumplimiento>
    <ap-registrar-revision [(calificacionId)]="revisando" (registro)="alRegistrar($event)" />
  `,
  styles: `
    .que { display: grid; gap: var(--s1); }
    .que a { display: inline-flex; align-items: center; min-height: var(--area-tactil); width: fit-content; color: var(--brand-texto); font-weight: 600; }
    .que a:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .que ap-boton { width: fit-content; }
    ap-alerta a { color: inherit; font-weight: 600; }
    ap-alerta a:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class BandejaDePlazos {
  private readonly sesion = inject(Sesion)
  private readonly plazos = plazosDeCumplimiento()
  protected readonly t = T
  protected readonly rev = textosRevision
  protected readonly dia = formatearDia
  protected readonly veFichas = tieneAlguno(this.sesion, ['PARTICIPANTES_LEER'])
  /** La revisión que se está registrando. */
  protected readonly revisando = signal<string | null>(null)
  protected readonly recibo = signal<RevisionRegistrada | null>(null)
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

  protected alRegistrar(recibo: RevisionRegistrada): void {
    this.recibo.set(recibo)
    void this.bandeja.recargar()
  }

  /** El enlace a donde se atiende, solo si esta sesión lo puede abrir. */
  protected destino(p: PlazoPendiente) {
    const d = T.tipos[p.tipo]
    return d.ruta && tieneAlguno(this.sesion, d.codigos ?? []) ? d : null
  }
}
