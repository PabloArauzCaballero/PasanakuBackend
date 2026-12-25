import { CabeceraDeSeccion } from '@aportaya/ui/cabecera-de-seccion/cabecera-de-seccion'
import { ChangeDetectionStrategy, Component, computed, signal } from '@angular/core'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { formatearDia } from '@aportaya/ui/fecha/fecha'
import { gruposDeBackoffice, type GrupoDeBackoffice } from '../../grupos/dominio/consulta-de-grupos'
import { tonoDeGrupo } from '../../grupos/listado-de-grupos'
import { textosGrupos } from '../../grupos/textos'
import { textosConfiguracion } from '../textos'
import { repartirGrupos } from './modelo-pantalla-parametros'

/**
 * «Qué grupos afecta» un cambio de parámetros (F3.S8.M4). Contrato real de `grupos` (`GET /grupos/backoffice`, solo
 * lectura, `ADMIN_PLATAFORMA` o `AUDITORIA_LEER`): los parámetros se congelan al iniciar el grupo, así que un cambio
 * rige solo para los grupos por iniciar. Resuelve los cuatro estados más «sin permiso»: quien administra parámetros
 * (`TARIFARIO_ADMINISTRAR`) no necesariamente puede leer grupos, y entonces lo dice en vez de quedar mudo.
 */
@Component({
  selector: 'ap-grupos-que-afecta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDeSeccion, ChipEstado, EstadoDePantalla, EstadoVacio],
  template: `
    <section class="grupos-afectados" aria-labelledby="grupos-afectados-titulo">
      <ap-cabecera-de-seccion idTitulo="grupos-afectados-titulo" [titulo]="t.titulo" />
      <p class="ayuda">{{ t.regla }}</p>
      <ap-estado-de-pantalla [recurso]="grupos" [vacio]="esVacio" [mensajeVacio]="t.vacio" [explicacionVacio]="t.vacioAyuda" [etiquetaDeCarga]="t.cargando" (reintentar)="grupos.reload()">
        <ng-template #plantillaError let-e>
          @if (e.estado === 403) {
            <ap-estado-vacio motivo="porPermiso" [titulo]="t.sinPermiso" [explicacion]="t.sinPermisoAyuda" />
          } @else {
            <ap-estado-vacio motivo="sinDatos" [titulo]="t.errorCarga" [explicacion]="e.mensaje" accionPropia="Volver a intentar" (actuar)="grupos.reload()" />
          }
        </ng-template>
        <p class="resumen" role="status">{{ t.resumen(reparto().afectados.length, reparto().conservan.length) }}</p>
        @if (reparto().afectados.length === 0) {
          <ap-estado-vacio motivo="sinDatos" [titulo]="t.sinPorIniciar" [explicacion]="t.sinPorIniciarAyuda" />
        } @else {
          <h3>{{ t.afectados }}</h3>
          <ul class="lista" [attr.aria-label]="t.afectados">
            @for (g of reparto().afectados; track g.grupoId) {
              <li class="grupo">
                <div class="identidad">
                  <strong class="nombre">{{ g.nombre }}</strong>
                  <code>{{ g.codigo }}</code>
                </div>
                <ap-chip-estado [tono]="tono(g.estado)">{{ estadoDe(g.estado) }}</ap-chip-estado>
                <dl class="datos">
                  <div><dt>{{ t.columnas.inicio }}</dt><dd>{{ g.fechaInicio ? dia(g.fechaInicio) : t.sinFecha }}</dd></div>
                  <div><dt>{{ t.columnas.cupos }}</dt><dd>{{ t.cupos(g.cuposOcupados, g.cuposTotales) }}</dd></div>
                </dl>
              </li>
            }
          </ul>
        }
        @if (reparto().conservan.length) {
          <h3>{{ t.conservan }}</h3>
          <ul class="lista" [attr.aria-label]="t.conservan">
            @for (g of reparto().conservan; track g.grupoId) {
              <li class="grupo">
                <div class="identidad">
                  <strong class="nombre">{{ g.nombre }}</strong>
                  <code>{{ g.codigo }}</code>
                </div>
                <ap-chip-estado [tono]="tono(g.estado)">{{ estadoDe(g.estado) }}</ap-chip-estado>
              </li>
            }
          </ul>
        }
        @if (reparto().cerrados > 0) { <p class="ayuda">{{ t.cerrados(reparto().cerrados) }}</p> }
        @if (reparto().total >= 200) { <p class="ayuda">{{ t.tope }}</p> }
      </ap-estado-de-pantalla>
    </section>
  `,
  styles: `
    :host { display: block; min-width: 0; }
    .grupos-afectados { display: grid; gap: var(--s3); min-width: 0; padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); box-shadow: var(--sombra-1); }
    h2, h3, p, dl, dd, ul { margin: 0; }
    h3 { font: var(--t-etiqueta); letter-spacing: var(--t-etiqueta-track); text-transform: uppercase; color: var(--text-2); margin-top: var(--s2); }
    .ayuda { color: var(--text-2); font: var(--t-cuerpo-chico); }
    .resumen { font: var(--t-cuerpo-chico); font-weight: 600; color: var(--text-2); }
    .lista { display: grid; gap: var(--s2); padding: 0; list-style: none; }
    .grupo { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: var(--s2) var(--s4); min-width: 0; padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface-2); }
    .identidad { display: grid; gap: var(--s1); min-width: 0; }
    .nombre { color: var(--text); overflow-wrap: anywhere; }
    code { font-family: var(--mono); font-size: .92em; color: var(--text-2); overflow-wrap: anywhere; }
    .datos { display: flex; flex-wrap: wrap; gap: var(--s1) var(--s4); flex-basis: 100%; }
    .datos div { display: flex; gap: var(--s2); align-items: baseline; }
    .datos dt { font: var(--t-cuerpo-chico); color: var(--text-2); }
    .datos dd { font: var(--t-cuerpo-chico); color: var(--text); font-variant-numeric: tabular-nums; white-space: nowrap; }
  `,
})
export class GruposQueAfecta {
  protected readonly t = textosConfiguracion.parametros.grupos
  protected readonly grupos = gruposDeBackoffice(signal(''))
  protected readonly esVacio = (g: GrupoDeBackoffice[]): boolean => !g?.length
  protected readonly reparto = computed(() => {
    const todos = this.grupos.hasValue() ? (this.grupos.value() ?? []) : []
    return { ...repartirGrupos(todos), total: todos.length }
  })
  protected tono(estado: string) { return tonoDeGrupo(estado) }
  protected estadoDe(estado: string): string { return textosGrupos.estados[estado] ?? estado }
  protected dia(fecha: string): string { return formatearDia(fecha) }
}
