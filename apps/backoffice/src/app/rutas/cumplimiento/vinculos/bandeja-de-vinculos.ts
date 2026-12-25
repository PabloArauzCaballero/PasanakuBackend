import { ChangeDetectionStrategy, Component, computed, signal } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { crearBandeja } from '../compartido/bandeja-por-cursor'
import { ListadoDeBandeja } from '../compartido/listado-de-bandeja'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { DialogoDeVinculo } from './dialogo-de-vinculo'
import { cargadorDeVinculos, TONO_DE_VINCULO, type DecisionDeVinculo, type EstadoDeVinculo, type PosibleVinculo } from './dominio/vinculos'
import { textosVinculos } from './textos'

const T = textosVinculos
const COLUMNAS: Columna<PosibleVinculo>[] = [
  { clave: 'persona', titulo: T.columnas.persona },
  { clave: 'dueno', titulo: T.columnas.dueno },
  { clave: 'razonSocial', titulo: T.columnas.razonSocial },
  { clave: 'parecido', titulo: T.columnas.parecido },
  { clave: 'estado', titulo: T.columnas.estado },
  { clave: 'desde', titulo: T.columnas.desde },
]

/** CU-143, flujos 6a.5 a 6a.9 · quién del equipo podría ser dueño de un negocio. El propio caso se ve y no se resuelve. */
@Component({
  selector: 'ap-bandeja-de-vinculos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, ChipEstado, DialogoDeVinculo, ListadoDeBandeja, MarcoDeCumplimiento],
  template: `
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="t.proposito" icono="persona">
      @if (hecho(); as d) { <ap-alerta tono="ok" role="status">{{ t.hecho[d] }}</ap-alerta> }
      @if (miAviso(); as m) { <ap-alerta tono="info">{{ m }}</ap-alerta> }
      <ap-listado-de-bandeja [titulo]="t.tabla" [columnas]="COLUMNAS" [bandeja]="bandeja" [identidad]="identidad" nombreDeRegistros="casos" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" ayudaDeBusqueda="Busca por nombre o negocio en la página cargada.">
        <ng-template #celda let-c let-columna="columna">
          @switch (columna.clave) {
            @case ('parecido') { {{ parecido[$any(c).parecido] }} }
            @case ('estado') { <ap-chip-estado [tono]="tonoDe($any(c).estado)">{{ estado[$any(c).estado] }}</ap-chip-estado> }
            @case ('desde') { {{ fecha($any(c).desde) }} }
            @default { {{ c[columna.clave] }} }
          }
        </ng-template>
        <ng-template #acciones let-c>
          @if (c.esSobreMi) { {{ t.mio }} }
          @else { <ap-acciones-de-fila [fila]="'el caso de ' + c.persona" [ver]="true" [textoVer]="t.resolver" (verPulsado)="abrir(c)" /> }
        </ng-template>
      </ap-listado-de-bandeja>
      <ap-dialogo-de-vinculo [caso]="elegido()" (cerrado)="elegido.set(null)" (resuelto)="alResolver($event)" />
    </ap-marco-de-cumplimiento>
  `,
})
export class BandejaDeVinculos {
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly parecido: Record<string, string> = T.parecido
  protected readonly estado: Record<string, string> = T.estado
  protected readonly tonoDe = (e: EstadoDeVinculo) => TONO_DE_VINCULO[e]
  protected readonly bandeja = crearBandeja<PosibleVinculo>({ cargador: cargadorDeVinculos(), camposDeBusqueda: ['persona', 'dueno', 'razonSocial'], opcionesPorPagina: [10, 25, 50] })
  protected readonly identidad = (c: PosibleVinculo) => c.vinculoId
  protected readonly fecha = (iso: string) => formatearFecha(iso)
  protected readonly elegido = signal<PosibleVinculo | null>(null)
  protected readonly hecho = signal<DecisionDeVinculo | null>(null)
  protected readonly miAviso = computed(() => {
    const mios = this.bandeja.filas().filter((c) => c.esSobreMi)
    if (!mios.length) return ''
    return mios.some((c) => c.estado === 'ABIERTO') ? T.aviso.ABIERTO : T.aviso.resuelto
  })

  protected abrir(c: PosibleVinculo): void {
    this.hecho.set(null)
    this.elegido.set(c)
  }

  protected alResolver(decision: DecisionDeVinculo): void {
    this.elegido.set(null)
    this.hecho.set(decision)
    this.bandeja.recargar()
  }
}
