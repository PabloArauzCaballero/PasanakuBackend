import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { BotonCopiar } from '@aportaya/ui/boton-copiar/boton-copiar'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { crearListado } from '@aportaya/ui/listado/crear-listado'
import { ListadoDeDatos, type CargaDeListado } from '@aportaya/ui/listado/listado'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { errorLeido } from '../../contabilidad/listado/paginas-por-numero'
import { DialogoFirmarPartida } from './dialogo-firmar-partida'
import { partidasAAclararDe, type Acto, type PartidaAAclarar } from './dominio/cu29-partidas-a-aclarar'
import { textosPartidas } from './textos'

type Situacion = keyof typeof textosPartidas.situaciones
const situacionDe = (p: PartidaAAclarar): Situacion => (!p.conQuienDevolver ? 'sinDestino' : p.propuesta ? 'propuesta' : 'pendiente')

/** CU-29 · la bandeja de las dos firmas. Ocultar un botón no protege nada: el servidor exige el permiso y dos personas. */
@Component({
  selector: 'ap-partidas-a-aclarar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, BotonCopiar, CabeceraDePagina, ChipEstado, DialogoFirmarPartida, EstadoVacio, ListadoDeDatos, Monto],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Tesorería" [titulo]="t.titulo" [descripcion]="t.proposito" />
      @if (hecho(); as h) { <ap-alerta tono="ok">{{ t.hecho[h] }}</ap-alerta> }
      @if (bloqueo(); as b) {
        @if (b === 'apagado') { <ap-estado-vacio icono="interruptor" [titulo]="t.apagado.titulo" [explicacion]="t.apagado.explicacion" /> }
        @else { <ap-estado-vacio motivo="porPermiso" titulo="No tenés acceso a esta bandeja." [explicacion]="t.denegado" /> }
      } @else {
        <ap-listado [titulo]="t.titulo" [columnas]="columnas" [listado]="listado" [carga]="carga()" [identidad]="identidad" nombreDeRegistros="partidas" ayudaDeBusqueda="Busca por grupo u origen" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionDelVacio" (reintentar)="cargar()">
          <ng-template #celda let-p let-c="columna">
            @switch (c.clave) {
              @case ('grupoId') {
                <span class="grupo">
                  <span><code [title]="p.grupoId">{{ abreviado(p.grupoId) }}</code><ap-boton-copiar [valor]="p.grupoId" etiqueta="Copiar el grupo" /></span>
                  <span class="nota">{{ t.origenes[p.origen] ?? p.origen }}</span>
                </span>
              }
              @case ('monto') { <ap-monto [monto]="p.monto" [moneda]="p.moneda" /> }
              @default { <ap-chip-estado [tono]="p.conQuienDevolver ? 'neutro' : 'aviso'">{{ t.situaciones[situacion(p)] }}</ap-chip-estado> }
            }
          </ng-template>
          <ng-template #acciones let-p>
            @if (actoPosible(p); as acto) { <ap-boton variante="secundario" (pulsado)="abrir(p, acto)">{{ t.botones[acto] }}</ap-boton> }
            @else if (p.propuestaPorMi) { <span class="nota mia">{{ t.esMia }}</span> }
          </ng-template>
        </ap-listado>
      }
      @if (firmando(); as f) { <ap-dialogo-firmar-partida [partida]="f.partida" [acto]="f.acto" (cerrar)="cerrar()" (firmada)="terminar(f.acto)" /> }
    </section>
  `,
  styles: `.pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); } .nota { color: var(--text-2); font: var(--t-cuerpo-chico); } .mia { display: inline-block; max-width: calc(var(--s7) * 3); white-space: normal; } .grupo { display: inline-grid; justify-items: start; } code { font-family: var(--mono); }`,
})
export class PartidasAAclarar {
  protected readonly t = textosPartidas
  private readonly sesion = inject(Sesion)
  private readonly servicio = partidasAAclararDe()
  private readonly filas = signal<readonly PartidaAAclarar[]>([])
  protected readonly carga = signal<CargaDeListado>({ tipo: 'cargando' })
  protected readonly bloqueo = signal<'apagado' | 'denegado' | null>(null)
  protected readonly firmando = signal<{ partida: PartidaAAclarar; acto: Acto } | null>(null)
  protected readonly hecho = signal<Acto | null>(null)
  private readonly prepara = computed(() => this.sesion.puede('REPARTO_RECARGOS_PREPARAR'))
  private readonly autoriza = computed(() => this.sesion.puede('REPARTO_RECARGOS_AUTORIZAR'))
  protected readonly situacion = situacionDe
  protected readonly abreviado = (id: string) => `${id.slice(0, 8)}…${id.slice(-4)}`
  protected readonly identidad = (p: PartidaAAclarar) => p.partidaId
  protected readonly columnas: Columna<PartidaAAclarar>[] = [
    // El origen va bajo el grupo: con una columna propia, la fija «Acciones» tapa la situación en pantallas angostas.
    { clave: 'grupoId', titulo: 'Grupo y origen' },
    { clave: 'monto', titulo: 'Importe' },
    { clave: 'propuesta', titulo: 'Situación' },
  ]
  protected readonly listado = crearListado<PartidaAAclarar>({
    filas: this.filas,
    camposDeBusqueda: ['grupoId', (p) => textosPartidas.origenes[p.origen]],
    filtros: [
      { nombre: 'situacion', etiqueta: 'Situación', valor: situacionDe, texto: (v) => textosPartidas.situaciones[v as Situacion] },
    ],
  })

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
    void this.cargar()
  }

  protected async cargar(): Promise<void> {
    this.carga.set({ tipo: 'cargando' })
    this.bloqueo.set(null)
    try {
      this.filas.set(await this.servicio.listar())
      this.carga.set({ tipo: 'lista' })
    } catch (e) {
      const leido = errorLeido(e)
      // La lectura tiene un solo rechazo propio: el interruptor apagado.
      if (leido.codigo === 'AP-CU29-08') this.bloqueo.set('apagado')
      else if (leido.estado === 403) this.bloqueo.set('denegado')
      else this.carga.set({ tipo: 'error', mensaje: leido.mensaje, idPeticion: leido.trazaId })
    }
  }

  protected actoPosible(p: PartidaAAclarar): Acto | null {
    if (!p.conQuienDevolver) return null
    if (!p.propuesta) return this.prepara() ? 'proponer' : null
    return this.autoriza() && !p.propuestaPorMi ? 'autorizar' : null
  }

  protected abrir(partida: PartidaAAclarar, acto: Acto): void {
    this.hecho.set(null)
    this.firmando.set({ partida, acto })
  }

  /** Al cerrar sin firmar también se vuelve a leer: un rechazo suele significar que la lista quedó vieja. */
  protected cerrar(): void {
    this.firmando.set(null)
    void this.cargar()
  }

  protected terminar(acto: Acto): void {
    this.hecho.set(acto)
    this.cerrar()
  }
}
