import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core'
import { Router } from '@angular/router'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { crearBandeja } from '../compartido/bandeja-por-cursor'
import { ListadoDeBandeja } from '../compartido/listado-de-bandeja'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { cargadorDeMedidasSinAviso, crearDuenoDeLaMedida, type MedidaSinAviso } from './dominio-medidas-sin-aviso'
import { textosMedidasSinAviso } from './textos-medidas-sin-aviso'

const T = textosMedidasSinAviso
const COLUMNAS: Columna<MedidaSinAviso>[] = [
  { clave: 'situacion', titulo: T.columnas.situacion },
  { clave: 'esperaDesde', titulo: T.columnas.esperaDesde },
  { clave: 'cautelar', titulo: T.columnas.cautelar },
]

/**
 * CU-134 · adonde lleva la alarma ALR-58: las medidas que esperan que conste el aviso, la que más espera primero. El
 * permiso lo decide el servidor de identidad (`PARTICIPANTES_LEER`).
 */
@Component({
  selector: 'ap-medidas-sin-aviso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, ChipEstado, Icono, ListadoDeBandeja, MarcoDeCumplimiento],
  template: `
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="t.proposito" icono="campana">
      @if (fallo()) { <ap-alerta tono="error" role="alert">{{ t.noSePudoAbrir }}</ap-alerta> }
      <ap-listado-de-bandeja [titulo]="t.tabla" [columnas]="columnas" [bandeja]="bandeja" [identidad]="identidad" nombreDeRegistros="medidas" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [ayudaDeBusqueda]="t.busqueda">
        <ng-template #celda let-x let-columna="columna">
          @switch (columna.clave) {
            @case ('situacion') { {{ t.situaciones[x.situacion] ?? x.situacion }} }
            @case ('esperaDesde') { {{ fecha(x.esperaDesde) }} · {{ t.dias(x.dias) }} }
            @case ('cautelar') { <ap-chip-estado [tono]="x.cautelar ? 'aviso' : 'neutro'">{{ x.cautelar ? t.frenada : t.sinFreno }}</ap-chip-estado> }
          }
        </ng-template>
        <ng-template #acciones let-x>
          <ap-acciones-de-fila [fila]="'medida que espera desde ' + fecha(x.esperaDesde)">
            <button apAccionDeFila type="button" [disabled]="abriendo() !== null" (click)="abrir(x)"><ap-icono nombre="persona" tamano="s4" /><span>{{ abriendo() === x.expedienteId ? t.abriendo : t.abrir }}</span></button>
          </ap-acciones-de-fila>
        </ng-template>
      </ap-listado-de-bandeja>
    </ap-marco-de-cumplimiento>
  `,
})
export class MedidasSinAviso {
  protected readonly t = T
  protected readonly columnas = COLUMNAS
  protected readonly fecha = (iso: string) => formatearFecha(iso, false)
  protected readonly identidad = (x: MedidaSinAviso) => x.expedienteId
  protected readonly bandeja = crearBandeja<MedidaSinAviso>({
    cargador: cargadorDeMedidasSinAviso(),
    camposDeBusqueda: [(x) => T.situaciones[x.situacion]],
  })
  private readonly duenoDe = crearDuenoDeLaMedida()
  private readonly router = inject(Router)
  protected readonly abriendo = signal<string | null>(null)
  protected readonly fallo = signal(false)

  protected async abrir(x: MedidaSinAviso): Promise<void> {
    if (this.abriendo()) return
    this.abriendo.set(x.expedienteId)
    this.fallo.set(false)
    try {
      await this.router.navigate(['/cumplimiento/participantes', await this.duenoDe(x.expedienteId)])
    } catch {
      this.fallo.set(true)
    } finally {
      this.abriendo.set(null)
    }
  }
}
