import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { Router } from '@angular/router'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { montoComoSeVe } from '../../operacion/comun/como-se-ve'
import { crearBandeja } from '../compartido/bandeja-por-cursor'
import { ListadoDeBandeja } from '../compartido/listado-de-bandeja'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { cargadorDeDescargos, type ResumenDeDescargoPendiente } from './dominio/descargos'
import { textosDescargos } from './textos'

const T = textosDescargos.lista
const nombre = (mapa: Readonly<Record<string, string>>, codigo: string) => mapa[codigo] ?? codigo
const COLUMNAS: Columna<ResumenDeDescargoPendiente>[] = [
  { clave: 'codigoExpediente', titulo: T.columnas.codigo, mono: true },
  { clave: 'tipo', titulo: T.columnas.tipo },
  { clave: 'severidad', titulo: T.columnas.severidad },
  { clave: 'estadoDelDescargo', titulo: T.columnas.estado },
  { clave: 'montoInvolucrado', titulo: T.columnas.monto },
  { clave: 'presentadoEn', titulo: T.columnas.presentado },
]
const EXPORTABLES: ColumnaExportable<ResumenDeDescargoPendiente>[] = [
  { clave: 'codigoExpediente', titulo: T.columnas.codigo },
  { clave: 'tipo', titulo: T.columnas.tipo, valor: (d) => nombre(textosDescargos.tipos, d.tipo) },
  { clave: 'severidad', titulo: T.columnas.severidad, valor: (d) => nombre(textosDescargos.severidades, d.severidad) },
  { clave: 'estadoDelDescargo', titulo: T.columnas.estado, valor: (d) => nombre(textosDescargos.estadosDelDescargo, d.estadoDelDescargo) },
  { clave: 'montoInvolucrado', titulo: T.columnas.monto, valor: (d) => montoComoSeVe(d.montoInvolucrado) },
  { clave: 'presentadoEn', titulo: T.columnas.presentado, valor: (d) => formatearFecha(d.presentadoEn) },
]

/**
 * P-12 · la cola de descargos presentados que nadie resolvió (`listarDescargosPendientes`, paginada en el servidor):
 * el más antiguo primero. «Revisar» abre el expediente con su argumento y su evidencia; resolver se hace ahí, después de
 * leer. No trae a la persona imputada. Estados: cargando, con datos, vacío que orienta, error con reintento y sin acceso.
 */
@Component({
  selector: 'ap-bandeja-de-descargos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, ChipEstado, ListadoDeBandeja, MarcoDeCumplimiento, Monto],
  template: `
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="t.proposito" icono="balanza">
      <ap-listado-de-bandeja [titulo]="t.tabla" [columnas]="COLUMNAS" [bandeja]="bandeja" [identidad]="identidad" [exportables]="EXPORTABLES" nombreDeRegistros="descargos" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" ayudaDeBusqueda="Busca por expediente, tipo, severidad o estado en la página cargada: el servidor no admite búsqueda.">
        <ng-template #celda let-d let-columna="columna">
          @switch (columna.clave) {
            @case ('tipo') { {{ nombre(tipos, d.tipo) }} }
            @case ('severidad') { {{ nombre(severidades, d.severidad) }} }
            @case ('estadoDelDescargo') { <ap-chip-estado tono="aviso">{{ nombre(estados, d.estadoDelDescargo) }}</ap-chip-estado> }
            @case ('montoInvolucrado') { <ap-monto [monto]="d.montoInvolucrado.monto" [moneda]="d.montoInvolucrado.moneda" /> }
            @case ('presentadoEn') { {{ fecha(d.presentadoEn) }} }
            @default { {{ d[columna.clave] }} }
          }
        </ng-template>
        <ng-template #acciones let-d>
          <ap-acciones-de-fila [fila]="'expediente ' + d.codigoExpediente" [ver]="true" (verPulsado)="revisar(d)" />
        </ng-template>
      </ap-listado-de-bandeja>
    </ap-marco-de-cumplimiento>
  `,
})
export class BandejaDeDescargos {
  private readonly router = inject(Router)
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly tipos = textosDescargos.tipos
  protected readonly severidades = textosDescargos.severidades
  protected readonly estados = textosDescargos.estadosDelDescargo
  protected readonly nombre = nombre
  protected readonly bandeja = crearBandeja<ResumenDeDescargoPendiente>({
    cargador: cargadorDeDescargos(),
    camposDeBusqueda: ['codigoExpediente', (d) => nombre(this.tipos, d.tipo), (d) => nombre(this.severidades, d.severidad), (d) => nombre(this.estados, d.estadoDelDescargo)],
  })
  protected readonly identidad = (d: ResumenDeDescargoPendiente) => d.expedienteId
  protected readonly fecha = (iso: string) => formatearFecha(iso)

  protected revisar(d: ResumenDeDescargoPendiente): void {
    void this.router.navigate(['/cumplimiento/descargos', d.expedienteId])
  }
}
