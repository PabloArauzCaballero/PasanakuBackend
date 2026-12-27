import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Icono } from '@aportaya/ui/icono/icono'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { cargadorDeDocumentosSinAutor, crearReconfirmacion, type DocumentoSinAutor } from '../dominio/cu102-autores'
import { crearListadoPorCursor } from '../listado/listado-por-cursor'
import { TablaPorCursor } from '../listado/tabla-por-cursor'
import { textosContabilidad } from '../textos'

const t = textosContabilidad.compras.sinAutor

const COLUMNAS: Columna<DocumentoSinAutor>[] = [
  { clave: 'documentoTipo', titulo: 'Documento' },
  { clave: 'referencia', titulo: 'Número', mono: true },
  { clave: 'terceroRazonSocial', titulo: 'Proveedor' },
]

const EXPORTABLES = [
  { clave: 'documento', titulo: 'Documento', valor: (d: DocumentoSinAutor) => t.tipos[d.documentoTipo] },
  { clave: 'numero', titulo: 'Número', valor: (d: DocumentoSinAutor) => d.referencia ?? '' },
  { clave: 'proveedor', titulo: 'Proveedor', valor: (d: DocumentoSinAutor) => d.terceroRazonSocial },
]

/** CU-102 · Reconfirmar proveedores, órdenes y facturas de antes que no dicen quién los cargó (R-CTB-15). */
@Component({
  selector: 'ap-tabla-de-documentos-sin-autor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, AreaDeTexto, Dialogo, ErrorDeEnvio, Icono, TablaPorCursor],
  template: `
    <ap-alerta tono="aviso" [titulo]="t.titulo">{{ t.explicacion }}</ap-alerta>
    @if (hecho(); as nombre) { <ap-alerta tono="ok" titulo="Reconfirmado">{{ t.hecho(nombre) }}</ap-alerta> }
    <ap-tabla-por-cursor [titulo]="t.titulo" [explicacionVacio]="t.explicacionVacio" [columnas]="COLUMNAS" [listado]="listado" [identidad]="identidad" [exportables]="EXPORTABLES" nombreDeRegistros="documentos" [textoVacio]="t.vacio" ayudaDeBusqueda="Busca por número o proveedor en la página cargada: el servidor no busca por texto.">
      <ng-template #celda let-d let-columna="columna">
        @switch (columna.clave) {
          @case ('documentoTipo') { {{ tipo(d) }} }
          @case ('referencia') { {{ d.referencia ?? '—' }} }
          @default { <span class="texto">{{ d.terceroRazonSocial }}</span> }
        }
      </ng-template>
      <ng-template #acciones let-d>
        @if (puede()) {
          <ap-acciones-de-fila [fila]="nombre(d)">
            <button type="button" apAccionDeFila [attr.aria-label]="'Reconfirmar: ' + nombre(d)" (click)="abrir(d)"><ap-icono nombre="verificado" tamano="s4" /><span>Reconfirmar</span></button>
          </ap-acciones-de-fila>
        } @else { <span class="texto">{{ t.sinPermiso }}</span> }
      </ng-template>
    </ap-tabla-por-cursor>

    @if (elegido(); as d) {
      <ap-dialogo [titulo]="'Reconfirmar: ' + nombre(d)" textoDeConfirmar="Reconfirmar" [cargando]="enviando()" [abierto]="true" [hayCambiosSinGuardar]="motivo().trim() !== ''" (abiertoChange)="cambiarApertura($event)" (confirmar)="reconfirmar(d)" (cancelar)="cambiarApertura(false)">
        <p>{{ t.confirmar[d.documentoTipo] }}</p>
        <ap-error-de-envio [error]="errorDeEnvio()" />
        <ap-area-de-texto [etiqueta]="t.motivo" [(valor)]="motivo" [error]="errorDeMotivo()" [maximo]="300" />
      </ap-dialogo>
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .texto { display: inline-block; max-width: 20rem; white-space: normal; overflow-wrap: anywhere; }
  `,
})
export class TablaDeDocumentosSinAutor {
  protected readonly t = t
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly identidad = (d: DocumentoSinAutor) => `${d.documentoTipo}-${d.documentoId}`
  protected readonly tipo = (d: DocumentoSinAutor) => t.tipos[d.documentoTipo]
  protected readonly nombre = (d: DocumentoSinAutor) => t.nombre(t.tipos[d.documentoTipo], d.referencia, d.terceroRazonSocial)
  private readonly sesion = inject(Sesion)
  protected readonly puede = computed(() => this.sesion.puede('CONTABILIDAD_ERP_COMPRAS') || this.sesion.puede('CONTABILIDAD_ERP_CUENTAS_POR_PAGAR'))
  protected readonly elegido = signal<DocumentoSinAutor | null>(null)
  protected readonly motivo = signal('')
  protected readonly errorDeMotivo = signal('')
  protected readonly enviando = signal(false)
  protected readonly hecho = signal<string | null>(null)
  protected readonly errorDeEnvio = signal<ErrorTraducido | null>(null)
  private readonly enviar = crearReconfirmacion()
  protected readonly listado = crearListadoPorCursor<DocumentoSinAutor>({ cargador: cargadorDeDocumentosSinAutor(), camposDeBusqueda: ['referencia', 'terceroRazonSocial'] })

  protected abrir(d: DocumentoSinAutor): void {
    this.motivo.set('')
    this.errorDeMotivo.set('')
    this.errorDeEnvio.set(null)
    this.hecho.set(null)
    this.elegido.set(d)
  }

  protected cambiarApertura(abierto: boolean): void {
    if (!abierto && !this.enviando()) this.elegido.set(null)
  }

  protected reconfirmar(d: DocumentoSinAutor): void {
    if (this.enviando()) return
    this.errorDeMotivo.set(this.motivo().trim() ? '' : t.faltaMotivo)
    if (this.errorDeMotivo()) return
    this.enviando.set(true)
    this.errorDeEnvio.set(null)
    this.enviar(d, this.motivo().trim()).subscribe({
      next: () => {
        this.enviando.set(false)
        this.elegido.set(null)
        this.hecho.set(this.nombre(d))
        this.listado.recargar()
      },
      error: (e: ErrorTraducido) => {
        this.enviando.set(false)
        this.errorDeEnvio.set(e)
        this.listado.recargar() // otra persona pudo haberse adelantado
      },
    })
  }
}
