import { ChangeDetectionStrategy, Component, computed, inject, signal, viewChild } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import { crearListado } from '@aportaya/ui/listado/crear-listado'
import { ListadoDeDatos } from '@aportaya/ui/listado/listado'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { denunciasDelChat, type DecisionDeDenuncia, type DenunciaParaModerar, type EstadoDeDenuncia } from '../dominio/cu158-denuncias-chat'
import { filtroEnElServidor } from '../dominio/lotes-por-cursor'
import { DialogoDeResolucion } from './dialogo-de-resolucion'
import { FichaDeDenuncia } from './ficha-de-denuncia'
import { MOTIVOS, textoDelMensaje, textosDelChat } from './textos-del-chat'

const t = textosDelChat
const VISTA_PREVIA = 80
/** La fila de la lista: lo mínimo que se ve; la denuncia completa queda en `origen` para la ficha. */
type Fila = { id: string; motivo: string; mensaje: string; creadaEn: string; estado: EstadoDeDenuncia; origen: DenunciaParaModerar }

const TONOS: Readonly<Record<EstadoDeDenuncia, 'aviso' | 'error' | 'ok'>> = { ABIERTA: 'aviso', PROCEDENTE: 'error', IMPROCEDENTE: 'ok' }

/**
 * MKT Ola 3 · H3.S5.M2 · CU-158 — **Denuncias del chat.** Lista de lo denunciado (abiertas por omisión; el filtro de estado
 * consulta al servidor), ficha con el mensaje y su contexto, y decisión con motivo y confirmación. Todo por el cliente
 * generado de `conversaciones` (`dominio/cu158-denuncias-chat.ts`). La pantalla solo ofrece decidir con
 * `CONVERSACIONES_MODERAR`, pero **quien autoriza es el servidor**: un 403 se muestra, no se esconde.
 */
@Component({
  selector: 'ap-pantalla-de-denuncias-del-chat',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, Boton, CabeceraDePagina, ChipEstado, DialogoDeResolucion, Fecha, FichaDeDenuncia, Icono, ListadoDeDatos],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina [eyebrow]="t.eyebrow" [titulo]="t.titulo" [descripcion]="t.proposito" />
      @if (resultado(); as r) { <ap-alerta tono="ok">{{ r }}</ap-alerta> }
      <ap-listado [titulo]="t.titulo" [columnas]="columnas" [listado]="listado" [carga]="lotes.carga()" [identidad]="porId" [exportable]="false" nombreDeRegistros="denuncias" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="vacio()" [explicacionVacio]="t.explicacionVacio" (reintentar)="lotes.recargar()">
        <ng-container accionesDeListado>
          @if (lotes.hayMas()) { <ap-boton icono="descargar" variante="fantasma" tamano="sm" [cargando]="lotes.cargandoMas()" (pulsado)="lotes.cargarMas()">{{ t.cargarMas }}</ap-boton> }
          @if (lotes.errorDeMas(); as e) { <span class="error" role="alert">{{ e }}</span> }
        </ng-container>
        <ng-template #celda let-d let-columna="columna">
          @switch (columna.clave) {
            @case ('motivo') { <ap-chip-estado tono="aviso">{{ d.motivo }}</ap-chip-estado> }
            @case ('mensaje') { <span class="mensaje">{{ d.mensaje }}</span> }
            @case ('creadaEn') { <ap-fecha [iso]="d.creadaEn" /> }
            @case ('estado') { <ap-chip-estado [tono]="tono(d)">{{ estadoTexto(d) }}</ap-chip-estado> }
            @default { {{ d[columna.clave] }} }
          }
        </ng-template>
        <ng-template #acciones let-d>
          <ap-acciones-de-fila [fila]="d.motivo">
            <button type="button" apAccionDeFila [attr.aria-label]="t.revisarDe(d.motivo)" (click)="revisar(d.origen)"><ap-icono nombre="mensaje" tamano="s4" /><span>{{ t.revisar }}</span></button>
          </ap-acciones-de-fila>
        </ng-template>
      </ap-listado>
    </section>
    <ap-ficha-de-denuncia [denuncia]="seleccionada()" [puedeDecidir]="puedeDecidir()" [(abierto)]="fichaAbierta" (decidir)="decidir($event)" />
    <ap-dialogo-de-resolucion (resuelta)="alResolver($event)" />
  `,
  styles: `
    ap-listado { grid-template-columns: minmax(0, 1fr); }
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .mensaje { display: block; min-width: 18ch; max-width: 44ch; color: var(--text-2); font: var(--t-cuerpo-chico); white-space: normal; overflow-wrap: anywhere; }
    .error { color: var(--err-texto); font: var(--t-cuerpo-chico); }
  `,
})
export class PantallaDeDenunciasDelChat {
  private readonly sesion = inject(Sesion)
  protected readonly t = t
  protected readonly lotes = denunciasDelChat()
  private readonly dialogo = viewChild.required(DialogoDeResolucion)
  protected readonly seleccionada = signal<DenunciaParaModerar | null>(null)
  protected readonly fichaAbierta = signal(false)
  protected readonly resultado = signal<string | null>(null)
  protected readonly puedeDecidir = () => this.sesion.puede('CONVERSACIONES_MODERAR')
  protected readonly porId = (f: Fila) => f.id
  protected readonly estadoTexto = (f: Fila) => t.estados[f.estado]
  protected readonly tono = (f: Fila) => TONOS[f.estado]
  private readonly filas = computed<Fila[]>(() =>
    this.lotes.filas().map((d) => {
      const texto = textoDelMensaje(d.mensaje)
      return {
        id: d.denuncia.denunciaId,
        motivo: MOTIVOS[d.denuncia.motivo],
        mensaje: texto.length > VISTA_PREVIA ? `${texto.slice(0, VISTA_PREVIA)}…` : texto,
        creadaEn: d.denuncia.creadaEn,
        estado: d.denuncia.estado,
        origen: d,
      }
    }),
  )
  protected readonly vacio = computed(() => (this.lotes.estado() === 'ABIERTA' ? t.sinDenuncias : t.sinDenunciasDecididas))

  protected readonly listado = crearListado<Fila>({
    filas: this.filas,
    camposDeBusqueda: ['motivo', 'mensaje'],
    filtros: [
      {
        nombre: 'estado',
        etiqueta: 'Estado de la denuncia',
        valor: (f) => (f.estado === 'ABIERTA' ? '' : f.estado),
        opciones: (['PROCEDENTE', 'IMPROCEDENTE'] as const).map((v) => ({ valor: v, texto: `${t.estados[v]}s` })),
        textoTodos: 'Abiertas (la cola)',
        ayuda: 'Se consulta al servidor. Sin elegir, la cola de abiertas.',
      },
    ],
  })
  protected readonly columnas: Columna<Fila>[] = [
    { clave: 'motivo', titulo: t.columnas.motivo },
    { clave: 'mensaje', titulo: t.columnas.mensaje },
    { clave: 'creadaEn', titulo: t.columnas.creadaEn },
    { clave: 'estado', titulo: t.columnas.estado },
  ]

  constructor() {
    inject(ExplicadorDeVista).fijar(t.proposito)
    filtroEnElServidor(this.listado, { recargar: (f) => this.lotes.recargar((f?.['estado'] as EstadoDeDenuncia | undefined) ?? 'ABIERTA') })
  }

  protected revisar(d: DenunciaParaModerar): void {
    this.resultado.set(null)
    this.seleccionada.set(d)
    this.fichaAbierta.set(true)
  }

  /** Decidir solo se ofrece con el permiso; el servidor lo vuelve a exigir. */
  protected decidir(decision: DecisionDeDenuncia): void {
    const d = this.seleccionada()
    if (!d || !this.puedeDecidir()) return
    this.dialogo().abrir(decision, (dec, motivo) => this.lotes.resolver(d.denuncia.denunciaId, dec, motivo))
  }

  protected alResolver(decision: DecisionDeDenuncia): void {
    const d = this.seleccionada()
    if (d && this.lotes.estado() === 'ABIERTA') this.lotes.quitar(d.denuncia.denunciaId)
    this.fichaAbierta.set(false)
    this.seleccionada.set(null)
    this.resultado.set(t.resuelta(decision))
  }
}
