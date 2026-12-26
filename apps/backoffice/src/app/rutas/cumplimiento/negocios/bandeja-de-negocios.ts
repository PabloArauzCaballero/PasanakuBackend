import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { Router } from '@angular/router'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { crearListado } from '@aportaya/ui/listado/crear-listado'
import { ListadoDeDatos } from '@aportaya/ui/listado/listado'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { filtroEnElServidor } from '../../publicidad/dominio/lotes-por-cursor'
import { TONO_DE_EXPEDIENTE } from '../../publicidad/socios/bandeja-de-socios'
import { TAMANO_DE_LOTE_DE_EXPEDIENTES, lotesDeExpedientes } from '../../publicidad/socios/dominio/expedientes'
import { ESTADOS_DE_EXPEDIENTE, type ExpedienteEnLista } from '../../publicidad/socios/dominio/tipos'
import { textosSocios } from '../../publicidad/socios/textos'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { textosNegocios } from './textos'

const T = textosNegocios
const ESTADOS = textosSocios.estados

/**
 * CU-143 · los negocios, para que Cumplimiento llegue a los documentos que solo Cumplimiento abre. Misma lectura que la
 * bandeja de Publicidad (`listarExpedientesDeSocio`, filtro de estado en el servidor), sin nada que cargue ni decida.
 */
@Component({
  selector: 'ap-bandeja-de-negocios',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Boton, ChipEstado, Fecha, ListadoDeDatos, MarcoDeCumplimiento],
  template: `
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="t.proposito" icono="banco">
      <ap-listado [titulo]="t.tabla" [columnas]="columnas" [listado]="listado" [carga]="lotes.carga()" [identidad]="porId" nombreDeRegistros="negocios" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" (reintentar)="lotes.recargar()">
        @if (lotes.hayMas() || lotes.errorDeMas()) {
          <div accionesDeListado class="mas" aria-live="polite">
            @if (lotes.errorDeMas()) { <span class="error" role="alert">{{ lotes.errorDeMas() }}</span> }
            @if (lotes.hayMas()) { <ap-boton icono="descargar" variante="fantasma" tamano="sm" [cargando]="lotes.cargandoMas()" (pulsado)="lotes.cargarMas()">{{ t.mas(lote) }}</ap-boton> }
          </div>
        }
        <ng-template #celda let-e let-columna="columna">
          @switch (columna.clave) {
            @case ('estado') { <ap-chip-estado [tono]="tono(e)">{{ estado(e) }}</ap-chip-estado> }
            @case ('creadoEn') { <ap-fecha [iso]="e.creadoEn" /> }
            @default { {{ e[columna.clave] }} }
          }
        </ng-template>
        <ng-template #acciones let-e><ap-acciones-de-fila [fila]="e.razonSocial" [ver]="true" (verPulsado)="abrir(e)" /></ng-template>
      </ap-listado>
    </ap-marco-de-cumplimiento>
  `,
  styles: `
    ap-listado { grid-template-columns: minmax(0, 1fr); }
    .mas { display: inline-flex; flex-wrap: wrap; align-items: center; gap: var(--s2); }
    .error { color: var(--err-texto); font: var(--t-cuerpo-chico); }
  `,
})
export class BandejaDeNegocios {
  private readonly router = inject(Router)
  protected readonly t = T
  protected readonly lote = TAMANO_DE_LOTE_DE_EXPEDIENTES
  protected readonly lotes = lotesDeExpedientes()
  protected readonly porId = (e: ExpedienteEnLista) => e.socioId
  protected readonly tono = (e: ExpedienteEnLista) => TONO_DE_EXPEDIENTE[e.estado]
  protected readonly estado = (e: ExpedienteEnLista) => ESTADOS[e.estado]
  protected readonly columnas: Columna<ExpedienteEnLista>[] = [
    { clave: 'razonSocial', titulo: 'Razón social', ordenable: true },
    { clave: 'estado', titulo: 'Estado', ordenable: true },
    { clave: 'creadoEn', titulo: 'Abierto', ordenable: true },
  ]
  protected readonly listado = crearListado<ExpedienteEnLista>({
    filas: this.lotes.filas,
    camposDeBusqueda: ['razonSocial', (e) => ESTADOS[e.estado]],
    filtros: [{ nombre: 'estado', etiqueta: 'Estado', valor: (e) => e.estado, opciones: ESTADOS_DE_EXPEDIENTE.map((v) => ({ valor: v, texto: ESTADOS[v] })), ayuda: 'Se consulta al servidor.' }],
    valorParaOrden: (e, clave) => (e as Record<string, unknown>)[clave],
  })

  constructor() {
    filtroEnElServidor(this.listado, this.lotes)
  }

  protected abrir(e: ExpedienteEnLista): void {
    void this.router.navigate(['/cumplimiento/negocios', e.socioId])
  }
}
