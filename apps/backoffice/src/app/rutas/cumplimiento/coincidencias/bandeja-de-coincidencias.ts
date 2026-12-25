import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { Router } from '@angular/router'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { crearBandeja } from '../compartido/bandeja-por-cursor'
import { ListadoDeBandeja } from '../compartido/listado-de-bandeja'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { cargadorDeCoincidencias, TONO_DE_ESTADO, type CoincidenciaDeSocio, type EstadoDeCoincidencia } from './dominio/coincidencias'
import { textosCoincidencias } from './textos'

const T = textosCoincidencias.lista
const COLUMNAS: Columna<CoincidenciaDeSocio>[] = [
  { clave: 'nombre', titulo: T.columnas.nombre },
  { clave: 'sobre', titulo: T.columnas.sobre },
  { clave: 'razonSocial', titulo: T.columnas.razonSocial },
  { clave: 'estado', titulo: T.columnas.estado },
  { clave: 'desde', titulo: T.columnas.desde },
]
// Sin el nombre: una planilla con personas señaladas por una lista no sale de la plataforma (deber de reserva).
const EXPORTABLES: ColumnaExportable<CoincidenciaDeSocio>[] = [
  { clave: 'cribadoId', titulo: 'Coincidencia' },
  { clave: 'estado', titulo: T.columnas.estado, valor: (c) => textosCoincidencias.estado[c.estado] },
  { clave: 'desde', titulo: T.columnas.desde, valor: (c) => formatearFecha(c.desde) },
]

/** CU-143 paso 6a · la cola del oficial: la más vieja primero. Se decide adentro, después de mirar el alta. */
@Component({
  selector: 'ap-bandeja-de-coincidencias',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, ChipEstado, ListadoDeBandeja, MarcoDeCumplimiento],
  template: `
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="t.proposito" icono="escudo">
      <ap-listado-de-bandeja [titulo]="t.tabla" [columnas]="COLUMNAS" [bandeja]="bandeja" [identidad]="identidad" [exportables]="EXPORTABLES" nombreDeRegistros="coincidencias" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" ayudaDeBusqueda="Busca por nombre o negocio en la página cargada.">
        <ng-template #celda let-c let-columna="columna">
          @switch (columna.clave) {
            @case ('sobre') { {{ sobre[$any(c).sobre] }} }
            @case ('estado') { <ap-chip-estado [tono]="tonoDe($any(c).estado)">{{ estado[$any(c).estado] }}</ap-chip-estado> }
            @case ('desde') { {{ fecha($any(c).desde) }} }
            @default { {{ c[columna.clave] }} }
          }
        </ng-template>
        <ng-template #acciones let-c>
          <ap-acciones-de-fila [fila]="'coincidencia de ' + c.nombre" [ver]="true" (verPulsado)="abrir(c)" />
        </ng-template>
      </ap-listado-de-bandeja>
    </ap-marco-de-cumplimiento>
  `,
})
export class BandejaDeCoincidencias {
  private readonly router = inject(Router)
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly sobre: Record<string, string> = textosCoincidencias.sobre
  protected readonly estado: Record<string, string> = textosCoincidencias.estado
  protected readonly tonoDe = (e: EstadoDeCoincidencia) => TONO_DE_ESTADO[e]
  protected readonly bandeja = crearBandeja<CoincidenciaDeSocio>({ cargador: cargadorDeCoincidencias(), camposDeBusqueda: ['nombre', 'razonSocial'], opcionesPorPagina: [10, 25, 50], filtros: [{ nombre: 'frenan', etiqueta: T.filtro.etiqueta, opciones: [{ valor: 'si', texto: T.filtro.frenan }], textoTodos: T.filtro.porResolver }] })
  protected readonly identidad = (c: CoincidenciaDeSocio) => c.cribadoId
  protected readonly fecha = (iso: string) => formatearFecha(iso)

  protected abrir(c: CoincidenciaDeSocio): void {
    void this.router.navigate(['/cumplimiento/coincidencias', c.cribadoId])
  }
}
