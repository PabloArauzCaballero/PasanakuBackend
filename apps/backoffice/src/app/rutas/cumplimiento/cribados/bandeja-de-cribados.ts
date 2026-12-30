import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { Router } from '@angular/router'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { CribadoDePersonaEnBandeja } from 'clientes/angular/cumplimiento'
import { Sesion } from '../../../nucleo/sesion'
import { tieneAlguno } from '../compartido/acceso'
import { crearBandeja } from '../compartido/bandeja-por-cursor'
import { opcionesDe } from '../compartido/campos'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { ListadoDeBandeja } from '../compartido/listado-de-bandeja'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { accionesDeCribados, cargadorDeCribados } from '../dominio/cribados'
import { textosCribados } from '../textos-cribados'
import { ControlDePersonas, type CargaDelControlDePersonas } from './control-de-personas'
import { DecidirCribado, type Acto } from './decidir-cribado'

const T = textosCribados
const COLUMNAS: Columna<CribadoDePersonaEnBandeja>[] = [
  { clave: 'creadoEn', titulo: T.columnas.creadoEn },
  { clave: 'persona', titulo: T.columnas.persona, mono: true },
  { clave: 'fuerza', titulo: T.columnas.fuerza },
  { clave: 'documentoComparado', titulo: T.columnas.documentoComparado },
  { clave: 'frenada', titulo: T.columnas.frenada },
  { clave: 'resultado', titulo: T.columnas.resultado },
  { clave: 'tipo', titulo: T.columnas.tipo },
]
const { POR_RESOLVER: PRIMERA, ...OTRAS } = T.situaciones
const fuerza = (c: CribadoDePersonaEnBandeja) => (c.fuerza ? T.fuerzas[c.fuerza] : '—')
const resultado = (c: CribadoDePersonaEnBandeja) => T.resultados[c.resultado] ?? c.resultado

/**
 * CU-06 · las coincidencias de personas con las listas y el control que las produce. Exige CRIBADO_VER; decidir, además,
 * CRIBADO_RESOLVER. La persona llega enmascarada, el servidor no muestra lo propio ni lo de quien comparte grupo o negocio con la
 * sesión, y deja rastro de cada fila vista. Sin descarga.
 */
@Component({
  selector: 'ap-bandeja-de-cribados',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MarcoDeCumplimiento, ListadoDeBandeja, ControlDePersonas, DecidirCribado, AccionesDeFila, Alerta, ChipEstado, Fecha],
  template: `
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="t.proposito" icono="persona">
      <ap-alerta tono="info">{{ t.reserva }}</ap-alerta>
      @if (recibo()) { <ap-alerta tono="ok">{{ recibo() }}</ap-alerta> }
      <ap-control-de-personas [carga]="control()" [puedeDecidir]="puedeDecidir()" (actualizar)="cargarControl()" (proponer)="abrir('proponer')" (aprobar)="abrir('aprobar')" />
      <ap-listado-de-bandeja [titulo]="t.tabla" [columnas]="COLUMNAS" [bandeja]="bandeja" [identidad]="identidad" [nombreDeRegistros]="t.registros" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [ayudaDeBusqueda]="t.busqueda">
        <ng-template #celda let-c let-columna="columna">
          @switch (columna.clave) {
            @case ('creadoEn') { <ap-fecha [iso]="c.creadoEn" /> }
            @case ('fuerza') { <ap-chip-estado [tono]="c.fuerza === 'FUERTE' ? 'error' : 'aviso'">{{ fuerza(c) }}</ap-chip-estado> }
            @case ('documentoComparado') { {{ c.documentoComparado ? t.comparado : t.sinComparar }} }
            @case ('frenada') { {{ c.frenada ? t.frenada : t.sinFreno }} }
            @case ('resultado') { {{ resultado(c) }} }
            @case ('tipo') { {{ t.tipos[c.tipo] ?? c.tipo }} }
            @default { {{ c[columna.clave] }} }
          }
        </ng-template>
        <ng-template #acciones let-c>
          <ap-acciones-de-fila [fila]="'coincidencia de ' + c.persona" [ver]="true" (verPulsado)="ver(c)" />
        </ng-template>
      </ap-listado-de-bandeja>
    </ap-marco-de-cumplimiento>
    @if (puedeDecidir()) { <ap-decidir-cribado [(abierto)]="decidiendo" [acto]="acto()" (hecho)="alDecidir($event)" /> }
  `,
})
export class BandejaDeCribados {
  private readonly router = inject(Router)
  private readonly sesion = inject(Sesion)
  private readonly acciones = accionesDeCribados()
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly fuerza = fuerza
  protected readonly resultado = resultado
  protected readonly identidad = (c: CribadoDePersonaEnBandeja) => c.cribadoId
  protected readonly bandeja = crearBandeja<CribadoDePersonaEnBandeja>({
    cargador: cargadorDeCribados(),
    camposDeBusqueda: ['persona', fuerza, resultado],
    filtros: [{ nombre: 'situacion', etiqueta: T.filtro, opciones: opcionesDe(OTRAS), textoTodos: PRIMERA }],
  })
  protected readonly puedeDecidir = computed(() => tieneAlguno(this.sesion, ['CRIBADO_RESOLVER']))
  protected readonly control = signal<CargaDelControlDePersonas>({ tipo: 'cargando' })
  protected readonly acto = signal<Acto>('proponer')
  protected readonly decidiendo = signal(false)
  protected readonly recibo = signal<string | null>(null)

  constructor() {
    void this.cargarControl()
  }

  protected ver(c: CribadoDePersonaEnBandeja): void {
    void this.router.navigate(['/cumplimiento/cribados', c.cribadoId])
  }

  protected abrir(acto: Acto): void {
    this.acto.set(acto)
    this.decidiendo.set(true)
  }

  protected alDecidir(recibo: string): void {
    this.recibo.set(recibo)
    void this.cargarControl()
  }

  protected async cargarControl(): Promise<void> {
    this.control.set({ tipo: 'cargando' })
    try {
      this.control.set({ tipo: 'listo', control: await this.acciones.control() })
    } catch (e) {
      this.control.set({ tipo: 'error', error: traducirError(e) })
    }
  }
}
