import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { Router } from '@angular/router'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { crearBandeja } from '../compartido/bandeja-por-cursor'
import { ListadoDeBandeja } from '../compartido/listado-de-bandeja'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { cargadorDeAnulaciones, type ResumenDeAnulacionPendiente } from './dominio/anulaciones'
import { textosDescargos } from './textos'
import { textosAnulacion } from './textos-anulacion'

const T = textosAnulacion.lista
const tipo = (codigo: string) => (textosDescargos.tipos as Readonly<Record<string, string>>)[codigo] ?? codigo
const COLUMNAS: Columna<ResumenDeAnulacionPendiente>[] = [
  { clave: 'codigoExpediente', titulo: T.columnas.codigo, mono: true },
  { clave: 'tipo', titulo: T.columnas.tipo },
  { clave: 'montoInvolucrado', titulo: T.columnas.monto },
  { clave: 'motivo', titulo: T.columnas.motivo },
  { clave: 'propuestaEn', titulo: T.columnas.propuesta },
  { clave: 'esMia', titulo: T.columnas.quien },
]

/** R-GAR-32 · las anulaciones que esperan a una segunda persona (`listarAnulacionesPendientes`). No trae a la persona. */
@Component({
  selector: 'ap-bandeja-de-anulaciones',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, ChipEstado, ListadoDeBandeja, MarcoDeCumplimiento],
  template: `
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="t.proposito" icono="balanza">
      <ap-listado-de-bandeja [titulo]="t.tabla" [columnas]="COLUMNAS" [bandeja]="bandeja" [identidad]="identidad" nombreDeRegistros="anulaciones" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" ayudaDeBusqueda="Busca por expediente o motivo en la página cargada: el servidor no admite búsqueda.">
        <ng-template #celda let-a let-columna="columna">
          @switch (columna.clave) {
            @case ('tipo') { {{ tipo(a.tipo) }} }
            @case ('montoInvolucrado') { {{ a.montoInvolucrado.monto }} {{ a.montoInvolucrado.moneda }} }
            @case ('propuestaEn') { {{ fecha(a.propuestaEn) }} }
            @case ('esMia') { <ap-chip-estado [tono]="a.esMia ? 'info' : 'aviso'">{{ a.esMia ? t.mia : t.ajena }}</ap-chip-estado> }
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
export class BandejaDeAnulaciones {
  private readonly router = inject(Router)
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly tipo = tipo
  protected readonly fecha = (iso: string) => formatearFecha(iso)
  protected readonly identidad = (a: ResumenDeAnulacionPendiente) => a.expedienteId
  protected readonly bandeja = crearBandeja<ResumenDeAnulacionPendiente>({
    cargador: cargadorDeAnulaciones(),
    camposDeBusqueda: ['codigoExpediente', 'motivo'],
  })

  protected abrir(a: ResumenDeAnulacionPendiente): void {
    void this.router.navigate(['/cumplimiento/descargos/anulaciones', a.expedienteId])
  }
}
