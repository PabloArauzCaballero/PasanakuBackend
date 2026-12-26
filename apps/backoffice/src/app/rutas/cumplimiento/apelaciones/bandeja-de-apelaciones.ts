import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { Router } from '@angular/router'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { crearBandeja } from '../compartido/bandeja-por-cursor'
import { ListadoDeBandeja } from '../compartido/listado-de-bandeja'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { diasSinAviso } from '../descargos/dominio/sin-aviso'
import { textosDescargos } from '../descargos/textos'
import { cargadorDeApelaciones, type ResumenDeApelacionPendiente } from './dominio/apelaciones'
import { PlazoDeLaApelacion } from './plazo-de-la-apelacion'
import { textosApelaciones } from './textos'

const T = textosApelaciones.lista
const COLUMNAS: Columna<ResumenDeApelacionPendiente>[] = [
  { clave: 'codigoExpediente', titulo: T.columnas.codigo, mono: true },
  { clave: 'tipo', titulo: T.columnas.tipo },
  { clave: 'presentadaEn', titulo: T.columnas.presentada },
  { clave: 'resolverAntesDe', titulo: T.columnas.plazo },
  { clave: 'impedimento', titulo: T.columnas.quien },
]

/**
 * CU-25 · las apelaciones que esperan respuesta (`listarApelacionesPendientes`), la más antigua primero, con hace cuánto se
 * presentó y cuánto queda para responder. «Ver» abre el caso: se decide ahí, después de leer. No trae a la persona, y a
 * quien resolvió el descargo le dice desde la lista que la tiene que resolver otra.
 */
@Component({
  selector: 'ap-bandeja-de-apelaciones',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, ChipEstado, ListadoDeBandeja, MarcoDeCumplimiento, PlazoDeLaApelacion],
  template: `
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="t.proposito" icono="balanza">
      <ap-listado-de-bandeja [titulo]="t.tabla" [columnas]="COLUMNAS" [bandeja]="bandeja" [identidad]="identidad" nombreDeRegistros="apelaciones" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" ayudaDeBusqueda="Busca por expediente o tipo en la página cargada: el servidor no admite búsqueda.">
        <ng-template #celda let-a let-columna="columna">
          @switch (columna.clave) {
            @case ('tipo') { {{ tipo(a) }} }
            @case ('presentadaEn') { {{ fecha(a.presentadaEn) }} · {{ antiguedad(a) }} }
            @case ('resolverAntesDe') { <ap-plazo-de-la-apelacion [plazo]="a.resolverAntesDe" /> }
            @case ('impedimento') {
              @if (a.impedimento) { <ap-chip-estado tono="aviso">{{ t.otraPersona }}</ap-chip-estado> } @else { {{ t.podesVos }} }
            }
            @default { {{ a[columna.clave] }} }
          }
        </ng-template>
        <ng-template #acciones let-a>
          <ap-acciones-de-fila [fila]="'expediente ' + a.codigoExpediente" [ver]="true" (verPulsado)="abrir(a)" />
        </ng-template>
      </ap-listado-de-bandeja>
    </ap-marco-de-cumplimiento>
  `,
})
export class BandejaDeApelaciones {
  private readonly router = inject(Router)
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly tipo = (a: ResumenDeApelacionPendiente) => textosDescargos.tipos[a.tipo] ?? a.tipo
  protected readonly fecha = (iso: string) => formatearFecha(iso, false)
  protected readonly antiguedad = (a: ResumenDeApelacionPendiente) => T.antiguedad(diasSinAviso(a.presentadaEn, Date.now()))
  protected readonly identidad = (a: ResumenDeApelacionPendiente) => a.expedienteId
  protected readonly bandeja = crearBandeja<ResumenDeApelacionPendiente>({
    cargador: cargadorDeApelaciones(),
    camposDeBusqueda: ['codigoExpediente', (a) => this.tipo(a)],
  })

  protected abrir(a: ResumenDeApelacionPendiente): void {
    void this.router.navigate(['/cumplimiento/apelaciones', a.expedienteId])
  }
}
