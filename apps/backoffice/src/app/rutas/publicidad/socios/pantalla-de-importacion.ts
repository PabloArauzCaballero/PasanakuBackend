import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { claveDeIdempotencia } from '../../../nucleo/idempotencia.interceptor'
import { accionesDeImportacion } from './dominio/importaciones'
import { errorDe, errorGeneral, traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { ImportacionDeCatalogo } from './dominio/tipos'
import { textosSocios } from './textos'
import { VistaPreviaDeFilas } from './vista-previa-de-filas'

const t = textosSocios.importacion

/**
 * CU-144 · Importar el catálogo de un socio: elegir planilla (y ZIP opcional), revisar la vista previa por celda y
 * confirmar o descartar. Con errores NO se ofrece confirmar (y el servidor igual responde 409 AP-CU144-02). Un 422
 * AP-CU144-01 o un 413 van junto a la planilla. Lo elegido se conserva si la carga falla; ningún botón admite doble envío.
 */
@Component({
  selector: 'ap-pantalla-de-importacion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ErrorDeEnvio, EstadoVacio, RouterLink, VistaPreviaDeFilas],
  template: `
    <section class="pantalla">
      <a class="volver" [routerLink]="['/publicidad/socios', socioId()]">← Volver al expediente</a>
      <ap-cabecera-de-pagina eyebrow="Socio comercial" [titulo]="t.titulo" [descripcion]="t.proposito" />
      @if (aviso()) { <ap-alerta [tono]="aviso() === t.confirmada ? 'ok' : 'info'">{{ aviso() }}</ap-alerta> }
      @if (!importacion() || cerrada()) {
        <div class="formulario">
          <label class="archivo" for="planilla">{{ t.planilla }}
            <input id="planilla" type="file" accept=".csv,.xlsx,text/csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" [attr.aria-invalid]="!!errorDePlanilla()" [attr.aria-describedby]="errorDePlanilla() ? 'planilla-error' : null" (change)="elegir($event, 'planilla')" />
          </label>
          @if (errorDePlanilla()) { <p class="error" id="planilla-error" role="alert">{{ errorDePlanilla() }}</p> }
          <label class="archivo" for="imagenes">{{ t.imagenes }}
            <input id="imagenes" type="file" accept=".zip,application/zip" (change)="elegir($event, 'imagenes')" />
          </label>
          <ap-error-de-envio [error]="general()" />
          <ap-boton variante="primario" icono="subir" [cargando]="ocupado() === 'cargar'" [deshabilitado]="!!ocupado()" (pulsado)="cargar()">{{ t.cargar }}</ap-boton>
        </div>
      } @else if (importacion(); as i) {
        <p class="resumen" role="status">{{ t.resumen(i.filasValidas, i.filasConError, i.filasTotal) }}</p>
        @if (i.filasConError > 0) { <ap-alerta tono="aviso">{{ t.conErrores }}</ap-alerta> }
        @if (i.filas.length === 0) { <ap-estado-vacio [titulo]="t.vacia" explicacion="El archivo no trae filas para importar. Revisá que tenga encabezados y datos, y volvé a subirlo." icono="sinResultados" /> }
        @else { <ap-vista-previa-de-filas [filas]="i.filas" /> }
        @if (i.proximoCursor) { <ap-boton icono="mas" [cargando]="ocupado() === 'mas'" [deshabilitado]="!!ocupado()" (pulsado)="masFilas()">{{ t.masFilas }}</ap-boton> }
        <ap-error-de-envio [error]="general()" />
        <div class="acciones">
          @if (i.estado === 'LISTA') { <ap-boton variante="primario" icono="aprobar" [cargando]="ocupado() === 'confirmar'" [deshabilitado]="!!ocupado()" (pulsado)="cerrar('confirmar')">{{ t.confirmar }}</ap-boton> }
          <ap-boton icono="eliminar" [cargando]="ocupado() === 'descartar'" [deshabilitado]="!!ocupado()" (pulsado)="cerrar('descartar')">{{ t.descartar }}</ap-boton>
        </div>
      }
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .volver { color: var(--brand-texto); font: var(--t-cuerpo-fuerte); text-decoration: none; min-height: var(--area-tactil); display: inline-flex; align-items: center; }
    .volver:focus-visible, input:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .formulario { display: grid; gap: var(--s3); max-width: 36rem; }
    .archivo { display: grid; gap: var(--s1); font: var(--t-etiqueta); }
    .archivo input::file-selector-button { font: var(--t-etiqueta); min-height: var(--area-tactil); margin-inline-end: var(--s3); padding: 0 var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface); color: var(--text); cursor: pointer; }
    .error { color: var(--err-texto); margin: 0; font: var(--t-cuerpo-chico); }
    .resumen { margin: 0; font: var(--t-cuerpo-fuerte); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s3); }
  `,
})
export class PantallaDeImportacion {
  readonly socioId = input.required<string>()
  private readonly acciones = accionesDeImportacion()
  protected readonly t = t
  protected readonly planilla = signal<File | null>(null)
  protected readonly imagenes = signal<File | null>(null)
  protected readonly importacion = signal<ImportacionDeCatalogo | null>(null)
  protected readonly ocupado = signal<'cargar' | 'mas' | 'confirmar' | 'descartar' | null>(null)
  protected readonly rechazo = signal<Rechazo | null>(null)
  protected readonly aviso = signal<string | null>(null)
  private clave = claveDeIdempotencia()
  protected readonly cerrada = computed(() => ['CONFIRMADA', 'DESCARTADA'].includes(this.importacion()?.estado ?? ''))
  protected readonly errorDePlanilla = () => errorDe(this.rechazo(), 'planilla')
  protected readonly general = () => errorGeneral(this.rechazo())

  protected elegir(evento: Event, cual: 'planilla' | 'imagenes'): void {
    const archivo = (evento.target as HTMLInputElement).files?.[0] ?? null
    ;(cual === 'planilla' ? this.planilla : this.imagenes).set(archivo)
    this.clave = claveDeIdempotencia()
    this.rechazo.set(null)
  }

  async cargar(): Promise<void> {
    if (this.ocupado()) return
    const planilla = this.planilla()
    if (!planilla) return this.rechazo.set({ mensaje: textosSocios.documentos.elegirArchivo, campo: 'planilla' })
    await this.ejecutar('cargar', async () => {
      this.importacion.set(await this.acciones.cargar(this.socioId(), planilla, this.imagenes(), this.clave))
      this.aviso.set(null)
    })
  }

  async masFilas(): Promise<void> {
    const i = this.importacion()
    if (!i?.proximoCursor) return
    await this.ejecutar('mas', async () => {
      const siguiente = await this.acciones.ver(this.socioId(), i.importacionId, i.proximoCursor ?? null)
      this.importacion.set({ ...siguiente, filas: [...i.filas, ...siguiente.filas] })
    })
  }

  async cerrar(accion: 'confirmar' | 'descartar'): Promise<void> {
    const i = this.importacion()
    if (!i) return
    await this.ejecutar(accion, async () => {
      const r = await this.acciones[accion](this.socioId(), i.importacionId)
      this.importacion.set(r)
      this.aviso.set(accion === 'confirmar' ? t.confirmada : t.descartada)
      this.planilla.set(null)
      this.clave = claveDeIdempotencia()
    })
  }

  private async ejecutar(accion: 'cargar' | 'mas' | 'confirmar' | 'descartar', trabajo: () => Promise<void>): Promise<void> {
    if (this.ocupado()) return
    this.ocupado.set(accion)
    this.rechazo.set(null)
    try {
      await trabajo()
    } catch (e) {
      this.rechazo.set(traducirRechazo(e, 'planilla'))
    } finally {
      this.ocupado.set(null)
    }
  }
}
