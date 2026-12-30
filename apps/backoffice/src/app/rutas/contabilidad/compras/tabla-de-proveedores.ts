import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { Sesion } from '../../../nucleo/sesion'
import { cargadorDeProveedores, type Proveedor, type SalidaDeAlta } from '../dominio/cu102-altas'
import { crearListadoPorCursor, opcionesDe } from '../listado/listado-por-cursor'
import { TablaPorCursor } from '../listado/tabla-por-cursor'
import { textosContabilidad } from '../textos'
import { CuentasDeProveedor } from './cuentas-de-proveedor'
import { NuevoProveedor } from './nuevo-proveedor'

const t = textosContabilidad.altas
const responsable = (p: Proveedor) => (p.sinAutor ? 'Por reconfirmar' : 'Sí')
const documento = (p: Proveedor) => (p.documentoFinal ? `…${p.documentoFinal}` : 'No se muestra')

const COLUMNAS: Columna<Proveedor>[] = [
  { clave: 'razonSocial', titulo: 'Proveedor' },
  { clave: 'documentoFinal', titulo: 'Documento' },
  { clave: 'creadoEn', titulo: 'Alta' },
  { clave: 'sinAutor', titulo: 'Con responsable' },
  { clave: 'estado', titulo: 'Estado' },
]
const EXPORTABLES = [
  { clave: 'razonSocial', titulo: 'Proveedor' },
  { clave: 'documento', titulo: 'Documento', valor: documento },
  { clave: 'creadoEn', titulo: 'Alta' },
  { clave: 'responsable', titulo: 'Con responsable', valor: responsable },
  { clave: 'estado', titulo: 'Estado', valor: (p: Proveedor) => t.estadosProveedor[p.estado] },
]

/** CU-102 · A quiénes se les compra. Del documento solo se ven sus tres últimos caracteres. */
@Component({
  selector: 'ap-tabla-de-proveedores',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, Boton, ChipEstado, CuentasDeProveedor, Fecha, Icono, NuevoProveedor, TablaPorCursor],
  template: `
    @if (puede()) { <div class="alta"><ap-boton variante="primario" (pulsado)="nuevo.set(true)">Nuevo proveedor</ap-boton></div> }
    @if (alta(); as a) { <ap-alerta [tono]="a.yaExistia ? 'aviso' : 'ok'" [titulo]="a.yaExistia ? 'Ya estaba registrado' : 'Proveedor dado de alta'">{{ a.yaExistia ? t.yaExistia(a.razonSocial ?? '') : t.proveedorCreado(a.razonSocial ?? '') }}</ap-alerta> }
    <ap-tabla-por-cursor titulo="Proveedores" [explicacionVacio]="t.sinProveedores" [columnas]="COLUMNAS" [listado]="listado" [identidad]="identidad" [exportables]="EXPORTABLES" nombreDeRegistros="proveedores" textoVacio="No hay proveedores con estos filtros." ayudaDeBusqueda="Busca por nombre en la página cargada.">
      <ng-template #celda let-p let-columna="columna">
        @switch (columna.clave) {
          @case ('documentoFinal') { <span class="texto">{{ documento(p) }}</span> }
          @case ('creadoEn') { <ap-fecha [iso]="p.creadoEn" [conHora]="false" /> }
          @case ('sinAutor') { <span class="texto">{{ responsable(p) }}</span> }
          @case ('estado') { <ap-chip-estado [tono]="p.estado === 'ACTIVO' ? 'ok' : p.estado === 'BLOQUEADO' ? 'error' : 'neutro'">{{ etiqueta(p) }}</ap-chip-estado> }
          @default { <span class="texto">{{ p.razonSocial }}</span> }
        }
      </ng-template>
      <ng-template #acciones let-p>
        <ap-acciones-de-fila [fila]="p.razonSocial">
          <button type="button" apAccionDeFila [attr.aria-label]="'Cuenta bancaria de ' + p.razonSocial" (click)="conCuentas.set(p)"><ap-icono nombre="moneda" tamano="s4" /><span>Cuenta bancaria</span></button>
        </ap-acciones-de-fila>
      </ng-template>
    </ap-tabla-por-cursor>
    @if (conCuentas(); as p) { <ap-cuentas-de-proveedor [terceroId]="p.terceroId" [nombre]="p.razonSocial" (cerrada)="conCuentas.set(null)" /> }
    @if (nuevo()) { <ap-nuevo-proveedor (creado)="alCrear($event)" (cerrado)="nuevo.set(false)" /> }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .alta { display: flex; justify-content: flex-end; }
    .texto { white-space: normal; overflow-wrap: anywhere; }
  `,
})
export class TablaDeProveedores {
  protected readonly t = t
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly documento = documento
  protected readonly responsable = responsable
  protected readonly identidad = (p: Proveedor) => p.terceroId
  protected readonly etiqueta = (p: Proveedor) => t.estadosProveedor[p.estado]
  private readonly sesion = inject(Sesion)
  protected readonly puede = computed(() => this.sesion.puede('CONTABILIDAD_ERP_COMPRAS'))
  protected readonly nuevo = signal(false)
  protected readonly conCuentas = signal<Proveedor | null>(null)
  protected readonly alta = signal<SalidaDeAlta | null>(null)
  protected readonly listado = crearListadoPorCursor<Proveedor>({
    cargador: cargadorDeProveedores(),
    camposDeBusqueda: ['razonSocial'],
    servidor: { nombre: 'estado', etiqueta: 'Estado del proveedor', opciones: opcionesDe(t.estadosProveedor) },
    textosDeError: textosContabilidad.erroresDeListado,
  })

  protected alCrear(salida: SalidaDeAlta): void {
    this.nuevo.set(false)
    this.alta.set(salida)
    this.listado.recargar()
  }
}
