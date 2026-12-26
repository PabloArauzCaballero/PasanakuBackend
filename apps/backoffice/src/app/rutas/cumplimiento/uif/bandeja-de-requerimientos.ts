import { ChangeDetectionStrategy, Component, computed, inject, signal, type WritableSignal } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { RequerimientoEnLista } from 'clientes/angular/cumplimiento'
import { Sesion } from '../../../nucleo/sesion'
import { tieneAlguno } from '../compartido/acceso'
import { crearBandeja } from '../compartido/bandeja-por-cursor'
import { opcionesDe } from '../compartido/campos'
import { ListadoDeBandeja } from '../compartido/listado-de-bandeja'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { avisoDePlazo, cargadorDeRequerimientos, esperaAprobacion, estaAbierto } from '../dominio/cu45-requerimientos'
import { textosUif } from '../textos-uif'
import { AprobarRespuesta } from './aprobar-respuesta'
import { PrepararRespuesta } from './preparar-respuesta'
import { RegistrarRequerimiento } from './registrar-requerimiento'

const T = textosUif.requerimientos
const COLUMNAS: Columna<RequerimientoEnLista>[] = [
  { clave: 'numeroOficio', titulo: T.columnas.numeroOficio, mono: true },
  { clave: 'autoridad', titulo: T.columnas.autoridad },
  { clave: 'fechaRecepcion', titulo: T.columnas.fechaRecepcion },
  { clave: 'plazoRespuesta', titulo: T.columnas.plazoRespuesta },
  { clave: 'estado', titulo: T.columnas.estado },
  { clave: 'conBloqueoDeSaldo', titulo: T.columnas.conBloqueoDeSaldo },
]
const autoridad = (r: RequerimientoEnLista) => textosUif.autoridades[r.autoridad] ?? r.autoridad
const estado = (r: RequerimientoEnLista) => esperaAprobacion(r) ? T.esperaAprobacion : textosUif.estadosDeRequerimiento[r.estado] ?? r.estado
const bloqueo = (r: RequerimientoEnLista) => (r.conBloqueoDeSaldo ? T.conBloqueo : T.sinBloqueo)
const EXPORTABLES: ColumnaExportable<RequerimientoEnLista>[] = [
  { clave: 'numeroOficio', titulo: T.columnas.numeroOficio },
  { clave: 'autoridad', titulo: T.columnas.autoridad, valor: autoridad },
  { clave: 'fechaRecepcion', titulo: T.columnas.fechaRecepcion, valor: (r) => formatearFecha(r.fechaRecepcion) },
  { clave: 'plazoRespuesta', titulo: T.columnas.plazoRespuesta, valor: (r) => formatearFecha(r.plazoRespuesta) },
  { clave: 'estado', titulo: T.columnas.estado, valor: estado },
  { clave: 'conBloqueoDeSaldo', titulo: T.columnas.conBloqueoDeSaldo, valor: bloqueo },
]

/**
 * CU-45 · la cola de requerimientos de autoridad (`listarRequerimientosDeAutoridad`), paginada por cursor en el
 * servidor. Registrar y preparar piden REQUERIMIENTO_AUTORIDAD_GESTIONAR; aprobar, REQUERIMIENTO_AUTORIDAD_APROBAR y ser otra persona.
 * La fila no muestra a la persona alcanzada (respuesta mínima). Las acciones de fila están mientras no esté respondido
 * ni archivado, y el plazo avisa desde tres días antes. Un oficio registrado es expediente: no se edita ni se elimina.
 */
@Component({
  selector: 'ap-bandeja-de-requerimientos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MarcoDeCumplimiento, ListadoDeBandeja, AccionesDeFila, Boton, ChipEstado, Alerta, Icono, RegistrarRequerimiento, PrepararRespuesta, AprobarRespuesta],
  template: `
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="t.proposito" icono="balanza">
      @if (puedeOperar()) { <ap-boton acciones variante="primario" icono="mas" (pulsado)="registrando.set(true)">{{ t.registrar }}</ap-boton> }
      @if (recibo()) { <ap-alerta tono="ok">{{ recibo() }}</ap-alerta> }
      <ap-listado-de-bandeja [titulo]="t.tabla" [columnas]="COLUMNAS" [bandeja]="bandeja" [identidad]="identidad" [exportables]="EXPORTABLES" nombreDeRegistros="requerimientos" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" ayudaDeBusqueda="Busca por oficio, autoridad o estado en la página cargada: el servidor no admite búsqueda. El estado filtra en el servidor.">
        <ng-template #celda let-r let-columna="columna">
          @switch (columna.clave) {
            @case ('autoridad') { {{ autoridad(r) }} }
            @case ('fechaRecepcion') { {{ fecha(r.fechaRecepcion) }} }
            @case ('plazoRespuesta') { {{ fecha(r.plazoRespuesta) }} @if (avisoDePlazo(r); as aviso) { <ap-chip-estado [tono]="aviso.tono">{{ aviso.texto }}</ap-chip-estado> } }
            @case ('estado') { {{ estado(r) }} }
            @case ('conBloqueoDeSaldo') { <ap-chip-estado [tono]="r.conBloqueoDeSaldo ? 'aviso' : 'neutro'">{{ bloqueo(r) }}</ap-chip-estado> }
            @default { {{ r[columna.clave] }} }
          }
        </ng-template>
        @if (puedeOperar() || puedeAprobar()) {
          <ng-template #acciones let-r>
            <ap-acciones-de-fila [fila]="'oficio ' + r.numeroOficio">
              @if (puedeAprobar() && esperaAprobacion(r)) {
                <button type="button" apAccionDeFila [attr.aria-label]="t.aprobar + ' la respuesta al oficio ' + r.numeroOficio" (click)="abrir(r, aprobando)"><ap-icono nombre="aprobar" tamano="s4" /><span>{{ t.aprobar }}</span></button>
              }
              @if (puedeOperar() && estaAbierto(r)) {
                <button type="button" apAccionDeFila [attr.aria-label]="textoDePreparar(r) + ' al oficio ' + r.numeroOficio" (click)="abrir(r, preparando)"><ap-icono nombre="mensaje" tamano="s4" /><span>{{ textoDePreparar(r) }}</span></button>
              }
            </ap-acciones-de-fila>
          </ng-template>
        }
      </ap-listado-de-bandeja>
    </ap-marco-de-cumplimiento>
    @if (puedeOperar()) {
      <ap-registrar-requerimiento [(abierto)]="registrando" (registro)="alTerminar(textos.registro.recibo($event.yaExistia))" />
      <ap-preparar-respuesta [(abierto)]="preparando" [requerimiento]="elegido()" (preparo)="alTerminar(textos.respuesta.recibo($event.yaExistia))" />
    }
    @if (puedeAprobar()) {
      <ap-aprobar-respuesta [(abierto)]="aprobando" [requerimiento]="elegido()" (aprobo)="alTerminar(textos.aprobacion.recibo($event.yaExistia))" />
    }
  `,
})
export class BandejaDeRequerimientos {
  private readonly sesion = inject(Sesion)
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly autoridad = autoridad
  protected readonly estado = estado
  protected readonly bloqueo = bloqueo
  protected readonly bandeja = crearBandeja<RequerimientoEnLista>({
    cargador: cargadorDeRequerimientos(),
    camposDeBusqueda: ['numeroOficio', autoridad, estado],
    filtros: [{ nombre: 'estados', etiqueta: 'Estado', opciones: opcionesDe(textosUif.estadosDeRequerimiento) }],
  })
  protected readonly identidad = (r: RequerimientoEnLista) => r.requerimientoId
  protected readonly fecha = (iso: string) => formatearFecha(iso)
  protected readonly textos = textosUif
  protected readonly estaAbierto = estaAbierto
  protected readonly esperaAprobacion = esperaAprobacion
  protected readonly avisoDePlazo = (r: RequerimientoEnLista) => avisoDePlazo(r)
  protected readonly textoDePreparar = (r: RequerimientoEnLista) => (esperaAprobacion(r) ? T.cambiar : T.preparar)

  protected readonly puedeOperar = computed(() => tieneAlguno(this.sesion, ['REQUERIMIENTO_AUTORIDAD_GESTIONAR']))
  protected readonly puedeAprobar = computed(() => tieneAlguno(this.sesion, ['REQUERIMIENTO_AUTORIDAD_APROBAR']))
  protected readonly registrando = signal(false)
  protected readonly preparando = signal(false)
  protected readonly aprobando = signal(false)
  protected readonly elegido = signal<RequerimientoEnLista | null>(null)
  protected readonly recibo = signal<string | null>(null)

  protected abrir(r: RequerimientoEnLista, dialogo: WritableSignal<boolean>): void {
    this.elegido.set(r)
    dialogo.set(true)
  }

  protected alTerminar(recibo: string): void {
    this.recibo.set(recibo)
    void this.bandeja.recargar()
  }
}
