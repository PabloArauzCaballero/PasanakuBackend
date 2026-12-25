import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { Router } from '@angular/router'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { crearBandeja } from '../compartido/bandeja-por-cursor'
import { ListadoDeBandeja } from '../compartido/listado-de-bandeja'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { cargadorDeDerechos, situacion, type FilaDeDerecho } from '../dominio/cu07-derechos'
import { textosDerechos } from './textos'

const T = textosDerechos.lista
const COLUMNAS: Columna<FilaDeDerecho>[] = [
  { clave: 'tipo', titulo: T.columnas.tipo },
  { clave: 'titularEnmascarado', titulo: T.columnas.titular, mono: true },
  { clave: 'estado', titulo: T.columnas.estado },
  { clave: 'recibidaEn', titulo: T.columnas.recibida },
  { clave: 'vence', titulo: T.columnas.vence },
]

/** CU-07 · los pedidos sobre datos personales, por vencimiento. Sin lo que escribió la persona: eso se ve al abrir, y queda registrado. */
@Component({
  selector: 'ap-bandeja-de-derechos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, ChipEstado, Fecha, ListadoDeBandeja, MarcoDeCumplimiento],
  template: `
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="t.proposito" icono="escudo">
      <ap-listado-de-bandeja [titulo]="t.tabla" [columnas]="COLUMNAS" [bandeja]="bandeja" [identidad]="identidad" nombreDeRegistros="pedidos" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [ayudaDeBusqueda]="t.ayuda">
        <ng-template #celda let-d let-columna="columna">
          @switch (columna.clave) {
            @case ('tipo') { {{ tipos[d.tipo] ?? d.tipo }} }
            @case ('estado') { @let s = situacion(d, ahora); <ap-chip-estado [tono]="s.tono">{{ s.texto }}</ap-chip-estado> }
            @case ('recibidaEn') { <ap-fecha [iso]="d.recibidaEn" [conHora]="false" /> }
            @case ('vence') { <ap-fecha [iso]="d.vence" [conHora]="false" /> }
            @default { {{ d[columna.clave] }} }
          }
        </ng-template>
        <ng-template #acciones let-d>
          <ap-acciones-de-fila [fila]="'pedido de ' + d.titularEnmascarado" [ver]="true" (verPulsado)="abrir(d)" />
        </ng-template>
      </ap-listado-de-bandeja>
    </ap-marco-de-cumplimiento>
  `,
})
export class BandejaDeDerechos {
  private readonly router = inject(Router)
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly tipos = textosDerechos.tipos
  protected readonly situacion = situacion
  protected readonly ahora = new Date().toISOString()
  protected readonly bandeja = crearBandeja<FilaDeDerecho>({
    cargador: cargadorDeDerechos(),
    camposDeBusqueda: ['titularEnmascarado', (d) => this.tipos[d.tipo], (d) => situacion(d, this.ahora).texto],
    filtros: [{ nombre: 'abiertas', etiqueta: T.filtro, textoTodos: T.abiertas, opciones: [{ valor: 'false', texto: T.cerradas }] }],
  })
  protected readonly identidad = (d: FilaDeDerecho) => d.solicitudId

  protected abrir(d: FilaDeDerecho): void {
    void this.router.navigate(['/cumplimiento/derechos', d.solicitudId])
  }
}
