import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado';
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos';
import type { ParticipanteResumen } from 'clientes/angular/identidad/model/participanteResumen';
import { textosParticipantes } from '../textos-participantes';

const T = textosParticipantes;
const COLUMNAS: Columna<ParticipanteResumen>[] = [
  { clave: 'codigoPublico', titulo: T.columnas.codigoPublico },
  { clave: 'nombreAbreviado', titulo: T.columnas.nombreAbreviado },
  { clave: 'estado', titulo: T.columnas.estado },
  { clave: 'nivelKyc', titulo: T.columnas.nivelKyc },
  { clave: 'tieneMedidaEnCurso', titulo: T.columnas.marcas },
];

/** CU-134 · las filas del padrón, ya enmascaradas por el servidor. Solo pinta. */
@Component({
  selector: 'ap-tabla-de-participantes',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TablaDeDatos, ChipEstado, RouterLink],
  template: `
    <ap-tabla-de-datos
      [titulo]="t.tabla"
      [columnas]="columnas"
      [filas]="filas()"
      [identidad]="identidad"
    >
      <ng-template #celda let-p let-columna="columna">
        @switch (columna.clave) {
          @case ('codigoPublico') {
            <a
              class="enlace"
              [routerLink]="['/cumplimiento/participantes', p.usuarioId]"
              [attr.aria-label]="t.abrir + ' ' + p.codigoPublico"
              >{{ p.codigoPublico }}</a
            >
          }
          @case ('estado') {
            <ap-chip-estado [tono]="p.estado === 'ACTIVO' ? 'ok' : 'aviso'">{{
              estado(p.estado)
            }}</ap-chip-estado>
          }
          @case ('tieneMedidaEnCurso') {
            {{ marcas(p) }}
          }
          @default {
            {{ p[columna.clave] }}
          }
        }
      </ng-template>
    </ap-tabla-de-datos>
  `,
  styles: `
    .enlace { color: var(--brand-texto); font-weight: 600; text-decoration: none; }
    .enlace:hover { text-decoration: underline; }
    .enlace:focus-visible { outline: var(--borde-foco) solid var(--brand); outline-offset: var(--borde-desfase); }
  `,
})
export class TablaDeParticipantes {
  readonly filas = input.required<ParticipanteResumen[]>();
  protected readonly t = T;
  protected readonly columnas = COLUMNAS;
  protected readonly identidad = (p: ParticipanteResumen) => p.usuarioId;
  protected readonly estado = (codigo: string) => T.estados[codigo] ?? codigo;

  protected marcas(p: ParticipanteResumen): string {
    const lista = [
      p.tieneMedidaEnCurso ? T.marcas.medida : null,
      p.tieneBloqueo ? T.marcas.bloqueo : null,
      p.tieneRestriccion ? T.marcas.restriccion : null,
    ].filter((m) => m !== null);
    return lista.length ? lista.join(' · ') : T.marcas.ninguna;
  }
}
