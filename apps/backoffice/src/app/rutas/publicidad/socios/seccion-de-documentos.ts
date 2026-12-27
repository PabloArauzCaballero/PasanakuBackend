import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Fecha, formatearFecha } from '@aportaya/ui/fecha/fecha'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { Progreso } from '@aportaya/ui/progreso/progreso'
import { claveDeIdempotencia } from '../../../nucleo/idempotencia.interceptor'
import { guardarArchivo } from '../../contabilidad/estados/guardar-archivo'
import { AperturaDeDocumento } from './apertura-de-documento'
import { TOPE_DE_ARCHIVO, accionesDeExpediente } from './dominio/expedientes'
import { errorDe, errorGeneral, traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { DocumentoDeSocio, TipoDeDocumento } from './dominio/tipos'
import { textosSocios } from './textos'

const t = textosSocios.documentos
let secuencia = 0
const FORMATO: Record<DocumentoDeSocio['tipoContenido'], string> = { 'application/pdf': 'PDF', 'image/jpeg': 'JPG', 'image/png': 'PNG' }
const EXTENSION: Record<DocumentoDeSocio['tipoContenido'], string> = { 'application/pdf': 'pdf', 'image/jpeg': 'jpg', 'image/png': 'png' }

/**
 * CU-143 · Los documentos del expediente: la lista con el TIPO REAL que detectó el servidor (por los primeros bytes,
 * no por la extensión) y la subida con su avance. El archivo de más de 10 MB se frena antes de subir; un 413 o un
 * 422 AP-CU143-03 se muestran junto al campo del archivo. Elegido el archivo, la clave de idempotencia queda fija:
 * reintentar ese mismo archivo no lo guarda dos veces. Lo elegido se conserva si la subida falla.
 */
@Component({
  selector: 'ap-seccion-de-documentos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AperturaDeDocumento, Boton, ChipEstado, ErrorDeEnvio, Fecha, ListaDeOpciones, Progreso],
  template: `
    <h2 class="titulo">{{ t.titulo }}</h2>
    @if (documentos().length === 0) {
      <p class="vacio">{{ t.vacio }}</p>
    } @else {
      <ul class="lista">
        @for (d of documentos(); track d.documentoId) {
          <li [class.reemplazado]="d.estado === 'REEMPLAZADO'">
            <span class="nombre">{{ tipos[d.tipo] }}</span>
            <span>{{ formato[d.tipoContenido] }} · {{ kb(d.tamanoBytes) }} KB</span>
            <ap-fecha [iso]="d.creadoEn" />
            <ap-chip-estado [tono]="d.estado === 'VIGENTE' ? 'ok' : 'apagado'">{{ d.estado === 'VIGENTE' ? t.vigente : t.reemplazado }}</ap-chip-estado>
            @if (abreReservados()) {
              <ap-boton variante="fantasma" tamano="sm" icono="candado" [deshabilitado]="bajando() !== null" (pulsado)="noSeBajo.set(''); pidiendo.set(d)">{{ t.abrir(nombre(d)) }}</ap-boton>
            } @else if (!d.reservado) {
              <ap-boton variante="fantasma" tamano="sm" icono="descargar" [cargando]="bajando() === d.documentoId" [deshabilitado]="bajando() !== null" (pulsado)="descargar(d)">{{ t.descargar(nombre(d)) }}</ap-boton>
            } @else { <span class="reservado">{{ t.reservado }}</span> }
          </li>
        }
      </ul>
    }
    @if (noSeBajo() && !pidiendo()) { <p class="error" role="alert">{{ t.noSeBajo(noSeBajo()) }}</p> }
    @if (abreReservados()) {
      <ap-apertura-de-documento [documento]="pidiendo()" [abriendo]="bajando() !== null" [error]="noSeBajo() ? t.noSeBajo(noSeBajo()) : ''" (cerrado)="pidiendo.set(null)" (conMotivo)="abrir($event)" />
    }
    @if (editable()) {
      <div class="subida">
        <ap-lista-de-opciones [etiqueta]="t.tipo" [opciones]="opciones" [(valor)]="tipo" />
        <div class="archivo">
          <label [for]="idArchivo">{{ t.archivo }}</label>
          <div class="selector">
            <input class="nativo" [id]="idArchivo" type="file" accept="application/pdf,image/jpeg,image/png" [attr.aria-invalid]="!!errorDeArchivo()" [attr.aria-describedby]="idArchivo + '-nombre' + (errorDeArchivo() ? ' ' + idArchivo + '-error' : '')" (change)="elegir($event)" />
            <span class="boton-archivo" aria-hidden="true">{{ t.elegirBoton }}</span>
            <span class="nombre-archivo" [id]="idArchivo + '-nombre'">{{ archivo()?.name ?? t.sinArchivo }}</span>
          </div>
          @if (errorDeArchivo()) { <p class="error" [id]="idArchivo + '-error'" role="alert">{{ errorDeArchivo() }}</p> }
        </div>
        @if (avance() !== null) { <ap-progreso [valor]="avance()!" [etiqueta]="t.subiendo(avance()!)" tono="accion" /> }
        <ap-error-de-envio [error]="general()" />
        <ap-boton variante="primario" icono="subir" [cargando]="subiendo()" [deshabilitado]="subiendo()" (pulsado)="subir()">{{ t.subir }}</ap-boton>
      </div>
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); }
    .titulo { font: var(--t-titulo-3); margin: 0; }
    .vacio { color: var(--text-2); margin: 0; }
    .lista { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s2); }
    .lista li { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s3); padding: var(--s2) 0; border-bottom: var(--borde-fino) solid var(--border); }
    .reemplazado { color: var(--text-3); }
    .reservado { color: var(--text-2); font: var(--t-cuerpo-chico); }
    .nombre { font-weight: 600; min-width: 12rem; }
    .subida { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); max-width: 36rem; }
    .archivo { display: grid; gap: var(--s1); }
    .archivo label { font: var(--t-etiqueta); }
    .selector { position: relative; display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s3); }
    .nativo { position: absolute; inset: 0; inline-size: 100%; block-size: 100%; opacity: 0; cursor: pointer; }
    .boton-archivo { font: var(--t-etiqueta); display: inline-flex; align-items: center; min-height: var(--area-tactil); padding: 0 var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface); color: var(--text); }
    .nombre-archivo { color: var(--text-2); overflow-wrap: anywhere; }
    .nativo:focus-visible ~ .boton-archivo { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .error { color: var(--err-texto); margin: 0; font: var(--t-cuerpo-chico); }
  `,
})
export class SeccionDeDocumentos {
  readonly socioId = input.required<string>()
  readonly documentos = input.required<DocumentoDeSocio[]>()
  readonly editable = input(true)
  /** Cumplimiento: abre cualquiera, siempre con motivo, también los que traen datos de una persona. El servidor lo vuelve a exigir. */
  readonly abreReservados = input(false)
  /** Tras el 201: quien aloja vuelve a pedir el expediente (faltantes al día). */
  readonly subido = output<DocumentoDeSocio>()

  private readonly acciones = accionesDeExpediente()
  protected readonly t = t
  protected readonly tipos = textosSocios.tiposDeDocumento
  protected readonly formato = FORMATO
  /** Id estable y único por instancia (para `for`/`aria-describedby`); no necesita ser impredecible. */
  protected readonly idArchivo = `archivo-de-documento-${++secuencia}`
  protected readonly opciones = (Object.keys(textosSocios.tiposDeDocumento) as TipoDeDocumento[]).map((v) => ({ valor: v, texto: textosSocios.tiposDeDocumento[v] }))
  protected readonly tipo = signal<string>('NIT')
  protected readonly archivo = signal<File | null>(null)
  protected readonly avance = signal<number | null>(null)
  protected readonly subiendo = signal(false)
  protected readonly rechazo = signal<Rechazo | null>(null)
  private clave = claveDeIdempotencia()
  protected readonly kb = (bytes: number) => Math.max(1, Math.round(bytes / 1024))
  protected readonly errorDeArchivo = () => errorDe(this.rechazo(), 'archivo')
  protected readonly general = () => errorGeneral(this.rechazo())

  protected readonly bajando = signal<string | null>(null)
  /** El nombre del que no se pudo bajar; vacío si no falló ninguno. */
  protected readonly noSeBajo = signal('')

  protected readonly pidiendo = signal<DocumentoDeSocio | null>(null)

  /** Con dos del mismo tipo, el nombre solo no dice cuál es: suma cuándo se subió, sin la zona, que ya está en la fila y no entra en 360 px. */
  protected nombre(d: DocumentoDeSocio): string {
    const repetido = this.documentos().filter((x) => x.tipo === d.tipo).length > 1
    return repetido ? `${this.tipos[d.tipo]} del ${formatearFecha(d.creadoEn).replace(' (La Paz)', '')}` : this.tipos[d.tipo]
  }

  protected descargar(d: DocumentoDeSocio): Promise<void> {
    return this.bajar(d, () => this.acciones.descargarDocumento(this.socioId(), d.documentoId))
  }

  protected async abrir(motivo: string): Promise<void> {
    const d = this.pidiendo()
    if (!d || this.bajando()) return
    await this.bajar(d, () => this.acciones.abrirReservado(this.socioId(), d.documentoId, motivo))
    if (!this.noSeBajo()) this.pidiendo.set(null)
  }

  private async bajar(d: DocumentoDeSocio, traer: () => Promise<Blob>): Promise<void> {
    if (this.bajando()) return
    this.bajando.set(d.documentoId)
    this.noSeBajo.set('')
    try {
      if (!guardarArchivo(await traer(), `${d.tipo.toLowerCase()}.${EXTENSION[d.tipoContenido]}`)) this.noSeBajo.set(this.nombre(d))
    } catch {
      this.noSeBajo.set(this.nombre(d))
    } finally {
      this.bajando.set(null)
    }
  }

  protected elegir(evento: Event): void {
    const archivo = (evento.target as HTMLInputElement).files?.[0] ?? null
    this.archivo.set(archivo)
    this.clave = claveDeIdempotencia()
    this.rechazo.set(archivo && archivo.size > TOPE_DE_ARCHIVO ? { mensaje: t.muyGrande, campo: 'archivo' } : null)
  }

  async subir(): Promise<void> {
    if (this.subiendo()) return
    const archivo = this.archivo()
    if (!archivo) return this.rechazo.set({ mensaje: t.elegirArchivo, campo: 'archivo' })
    if (archivo.size > TOPE_DE_ARCHIVO) return this.rechazo.set({ mensaje: t.muyGrande, campo: 'archivo' })
    this.subiendo.set(true)
    this.rechazo.set(null)
    this.avance.set(0)
    try {
      const doc = await this.acciones.subirDocumento(this.socioId(), this.tipo() as TipoDeDocumento, archivo, this.clave, (p) => this.avance.set(p))
      this.archivo.set(null)
      this.clave = claveDeIdempotencia()
      this.subido.emit(doc)
    } catch (e) {
      this.rechazo.set(traducirRechazo(e, 'archivo'))
    } finally {
      this.subiendo.set(false)
      this.avance.set(null)
    }
  }
}
