import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core'
import { RouterLink } from '@angular/router'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { GraficoDeEvolucion } from '@aportaya/ui/grafico-de-evolucion/grafico-de-evolucion'
import { Icono } from '@aportaya/ui/icono/icono'
import { TarjetaKPI } from '@aportaya/ui/tarjeta-kpi/tarjeta-kpi'
import { FUERA_DEL_LIBRO, ICONO_DE_GRUPO } from './dominio/catalogo-de-tableros'
import { Sesion } from '../../nucleo/sesion'
import { seDibuja } from './dominio/evolucion'
import type { Tarjeta } from './dominio/indicadores'
import { listaDe } from './dominio/listas'
import { TONO_DE_DIFERENCIA } from './dominio/para-mirar-primero'
import { idDeTarjeta } from './para-mirar-primero'
import { textosTablero } from './textos'

/**
 * Un grupo de indicadores del tablero por rol, presentacional: título con su ícono y una tarjeta por indicador. Un
 * indicador con valor es una `ap-tarjeta-kpi`; uno suprimido o sin datos **no** se dibuja como cifra (borde punteado y
 * el motivo), para que nadie lea un cero que nadie midió.
 */
@Component({
  selector: 'ap-grupo-de-indicadores',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChipEstado, GraficoDeEvolucion, Icono, RouterLink, TarjetaKPI],
  template: `
    <section class="bloque" [attr.aria-label]="nombre()">
      <h2><ap-icono [nombre]="icono()" tamano="s5" />{{ nombre() }}</h2>
      <ul class="grilla">
        @for (k of tarjetas(); track k.codigo + (k.moneda ?? '')) {
          <li [attr.data-indicador]="k.codigo">
            @switch (k.estado) {
              @case ('valor') {
                <div class="tarjeta" [id]="id(k)" tabindex="-1">
                  <ap-tarjeta-kpi [etiqueta]="k.nombre" [valor]="k.moneda ? k.valor! : k.texto!" [moneda]="k.moneda" [variacion]="k.variacion" [icono]="icono()" [tono]="k.diferencia ? TONO[k.diferencia] : 'neutro'" />
                  @if (FUERA_DEL_LIBRO.has(k.codigo)) { <p class="casos">{{ t.fueraDelLibro }}</p> }
                  @if (k.diferencia; as d) { <p class="diferencia"><ap-chip-estado [tono]="TONO[d]">{{ t.diferencia[d].titulo }}</ap-chip-estado> {{ t.diferencia[d].explicacion }}</p> }
                  @if (k.casos !== undefined) { <p class="casos">{{ t.casos(k.casos) }}</p> }
                  @if (k.corregido) { <p class="casos">{{ t.corregido }}</p> }
                  @if (k.evolucion?.haceUnAnio) { <p class="casos">{{ t.haceUnAnio(k.evolucion!.haceUnAnio!) }}</p> }
                  @if (k.evolucion?.desde) { <p class="casos">{{ t.datosDesde(k.evolucion!.desde!) }}</p> }
                  @if (k.forma !== 'CIFRA' && seDibuja(k.evolucion)) { <ap-grafico-de-evolucion [forma]="FORMA[k.forma ?? 'LINEA']" [etiqueta]="conMoneda(k)" [puntos]="k.evolucion!.puntos" /> }
                  @if (lista(k); as l) { <a class="lista" [routerLink]="l.ruta">{{ t.verLista(l.texto) }}</a> }
                </div>
              }
              @case ('sinPermiso') {
                <div class="sin-valor" role="group" [attr.aria-label]="k.nombre">
                  <p class="rotulo"><ap-icono nombre="candado" tamano="s4" />{{ k.nombre }}</p>
                  <ap-chip-estado tono="neutro">{{ t.sinPermiso }}</ap-chip-estado>
                  <p class="explicacion">{{ t.sinPermisoExplicacion }}</p>
                </div>
              }
              @case ('suprimido') {
                <div class="sin-valor" role="group" [attr.aria-label]="conMoneda(k)">
                  <p class="rotulo"><ap-icono nombre="candado" tamano="s4" />{{ conMoneda(k) }}</p>
                  <ap-chip-estado tono="neutro">{{ t.suprimido }}</ap-chip-estado>
                  <p class="explicacion">{{ t.ocultoPor[k.oculto!](k.minimoCasos) }}</p>
                </div>
              }
              @default {
                <div class="sin-valor" role="group" [attr.aria-label]="k.nombre">
                  <p class="rotulo"><ap-icono nombre="sinResultados" tamano="s4" />{{ k.nombre }}</p>
                  <ap-chip-estado tono="neutro">{{ t.sinDatos }}</ap-chip-estado>
                  <p class="explicacion">{{ k.motivo ? t.motivos[k.motivo] : t.sinDatosExplicacion }}</p>
                  @if (k.corregido) { <p class="explicacion">{{ t.corregido }}</p> }
                </div>
              }
            }
          </li>
        }
      </ul>
    </section>
  `,
  styles: `
    .bloque { display: grid; gap: var(--s3); }
    h2 { display: flex; align-items: center; gap: var(--s2); margin: 0; font-size: 1.15em; color: var(--text); }
    .grilla { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, 15rem), 1fr)); align-items: start; gap: var(--s4); }
    /* El número y su contexto son una sola pieza: la tarjeta del kit pone la cifra y el marco lo pone esta. */
    .tarjeta { box-sizing: border-box; padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); box-shadow: var(--sombra-1); }
    .tarjeta:focus-visible, .tarjeta:focus { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .tarjeta ap-tarjeta-kpi, .tarjeta ap-tarjeta-kpi:hover { padding: 0; border: 0; border-radius: 0; background: transparent; box-shadow: none; transform: none; }
    .sin-valor { display: grid; gap: var(--s2); align-content: start; box-sizing: border-box; padding: var(--s4); border: var(--borde-fino) dashed var(--border); border-radius: var(--r-lg); background: var(--surface); }
    .sin-valor p, .casos { margin: 0; }
    .rotulo { display: flex; align-items: center; gap: var(--s1); color: var(--text-2); font-weight: 600; font-size: .9em; }
    .explicacion, .casos { color: var(--text-2); }
    .lista { display: inline-flex; align-items: center; min-height: var(--area-tactil); color: var(--text); font-weight: 600; }
    .lista:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    ap-grafico-de-evolucion { margin-top: var(--s2); }
    .diferencia { margin: var(--s2) 0 0; color: var(--text-2); font-size: .85em; }
    .casos { margin-top: var(--s1); font-size: .85em; }
  `,
})
export class GrupoDeIndicadores {
  protected readonly t = textosTablero.porRol
  readonly nombre = input.required<string>()
  readonly tarjetas = input.required<readonly Tarjeta[]>()
  private readonly sesion = inject(Sesion)
  protected readonly seDibuja = seDibuja
  protected readonly FUERA_DEL_LIBRO = FUERA_DEL_LIBRO
  protected readonly TONO = TONO_DE_DIFERENCIA
  protected readonly id = idDeTarjeta
  protected readonly FORMA = { CIFRA: 'linea', LINEA: 'linea', BARRAS: 'barras', TABLA: 'tabla' } as const
  protected readonly icono = computed(() => ICONO_DE_GRUPO[this.nombre()] ?? 'grafico')

  /** Solo si esta sesión puede abrirla: ver el número no da permiso para ver el detalle. */
  protected lista(k: Tarjeta) {
    return listaDe(k.codigo, this.sesion)
  }

  /** Dos monedas ocultas del mismo indicador serían dos tarjetas iguales. */
  protected conMoneda(k: Tarjeta): string {
    return k.moneda ? `${k.nombre} (${k.moneda})` : k.nombre
  }
}
