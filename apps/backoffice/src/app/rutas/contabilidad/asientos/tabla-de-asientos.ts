import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import { RouterLink } from '@angular/router'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { AsientoDelMayor } from '../dominio/cu192-libro'
import { nombreDelTipo, SITUACIONES, textosDelLibro } from '../textos-del-libro'

const C = textosDelLibro.libro.columnas
const COLUMNAS: Columna<AsientoDelMayor>[] = [
  { clave: 'numero', titulo: C.numero },
  // Segunda y no última: en una tablet la última queda fuera de la vista, y un asiento reversado se leería como vigente.
  { clave: 'situacion', titulo: C.situacion },
  { clave: 'fecha', titulo: C.fecha },
  { clave: 'operacion', titulo: C.operacion },
  { clave: 'glosa', titulo: C.glosa },
  { clave: 'totalDebe', titulo: C.totalDebe, numerica: true },
  { clave: 'totalHaber', titulo: C.totalHaber, numerica: true },
]

/** Los asientos en una tabla: la del libro y la de los que no cuadran. Un asiento roto se marca y no muestra un total único. */
@Component({
  selector: 'ap-tabla-de-asientos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChipEstado, Fecha, Monto, RouterLink, TablaDeDatos],
  template: `
    <ap-tabla-de-datos [titulo]="titulo()" [tituloVisible]="false" [columnas]="columnas" [filas]="filas()" [identidad]="identidad">
      <ng-template #celda let-a let-columna="columna">
        @switch (columna.clave) {
          @case ('numero') { <a class="enlace" [routerLink]="['/contabilidad/asientos', a.asientoId]" [attr.aria-label]="'Ver el asiento ' + a.numero">{{ a.numero }}</a> }
          @case ('fecha') { <ap-fecha [iso]="a.fecha" /> }
          @case ('operacion') { {{ tipoDe(a) }} }
          @case ('totalDebe') { @if (a.moneda) { <ap-monto [monto]="a.totalDebe" [moneda]="a.moneda" [etiqueta]="columna.titulo" /> } @else { {{ sinTotal(a) }} } }
          @case ('totalHaber') { @if (a.moneda) { <ap-monto [monto]="a.totalHaber" [moneda]="a.moneda" [etiqueta]="columna.titulo" /> } @else { {{ sinTotal(a) }} } }
          @case ('situacion') {
            <span class="chips">
              @if (!a.cuadra) { <ap-chip-estado tono="error">{{ t.noCuadra }}</ap-chip-estado> }
              <ap-chip-estado [tono]="situaciones[a.situacion]!.tono">{{ situaciones[a.situacion]!.texto }}</ap-chip-estado>
            </span>
          }
          @default { <span class="detalle">{{ a.glosa }}</span> }
        }
      </ng-template>
    </ap-tabla-de-datos>
  `,
  styleUrl: './enlace.css',
  styles: `
    :host { display: block; min-width: 0; }
    .chips { display: inline-flex; flex-wrap: wrap; gap: var(--s1); }
    .detalle { display: block; min-width: 14rem; overflow-wrap: break-word; }
  `,
})
export class TablaDeAsientos {
  readonly titulo = input.required<string>()
  readonly filas = input.required<AsientoDelMayor[]>()
  protected readonly t = textosDelLibro.libro
  protected readonly columnas = COLUMNAS
  protected readonly situaciones = SITUACIONES
  protected readonly identidad = (a: AsientoDelMayor) => a.asientoId
  protected readonly tipoDe = (a: AsientoDelMayor) => nombreDelTipo(a.operacion?.tipoDeMovimiento ?? a.origenTipo)
  protected readonly sinTotal = (a: AsientoDelMayor) => (a.totales.length > 1 ? this.t.variasMonedas : this.t.sinLineas)
}
