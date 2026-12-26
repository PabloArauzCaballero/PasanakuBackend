import { ChangeDetectionStrategy, Component, computed, signal } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { BarraDePasos } from '@aportaya/ui/barra-de-pasos/barra-de-pasos'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { NotaDeVista } from '@aportaya/ui/nota-de-vista/nota-de-vista'
import { crearApiDelSocio } from '../../nucleo/api-del-socio'
import { ClaveDeOperacion } from '../../nucleo/clave-de-operacion'
import type { ErrorTraducido } from '../../nucleo/errores'
import { errorDeFormulario, type ErrorDeFormulario } from '../../nucleo/errores-de-campo'
import { CampoDeArchivo } from '../comun/campo-de-archivo'
import { COLUMNAS, errorDePlanilla, errorDeZip, paraUnaPlanilla, type Importacion } from './dominio/importacion'
import { PlantillaDeCatalogo } from './plantilla-de-catalogo'
import { VistaPreviaDeImportacion } from './vista-previa-de-importacion'

type Campo = 'planilla' | 'imagenes'
const PASOS = ['Cargar la planilla', 'Revisar', 'Listo']

/**
 * CU-144 · importar el catálogo en tres pasos: cargar (planilla y ZIP de imágenes), revisar la vista previa validada por
 * celda, y confirmar o descartar. NADA se crea hasta confirmar; confirmar dos veces crea una sola vez (clave de
 * idempotencia y precondición en el servidor). Cada envío bloquea su botón mientras viaja.
 */
@Component({
  selector: 'ap-vista-de-importacion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, BarraDePasos, Boton, CabeceraDePagina, CampoDeArchivo, DialogoDeConfirmacion, NotaDeVista, PlantillaDeCatalogo, RouterLink, VistaPreviaDeImportacion],
  template: `
    <ap-cabecera-de-pagina eyebrow="Negocio" titulo="Importar catálogo" descripcion="Cargá muchos productos de una vez desde una planilla. Antes de crear nada, te mostramos cómo quedó cada fila." />
    <ap-barra-de-pasos [pasos]="pasos" [actual]="paso()" />

    @switch (paso()) {
      @case (1) {
        <form class="tarjeta" novalidate aria-labelledby="titulo-carga" (submit)="$event.preventDefault(); cargar()">
          <h2 id="titulo-carga">Elegí tus archivos</h2>
          <ap-plantilla-de-catalogo />
          <ap-campo-de-archivo etiqueta="Planilla de productos" aceptar=".csv,.xlsx" icono="archivoCsv" ayuda="CSV o XLSX, hasta 500 filas y 2 MB." [error]="errorDe('planilla')" (elegido)="planilla.set($event); limpiar()" />
          <ap-campo-de-archivo etiqueta="Imágenes en ZIP" aceptar=".zip" icono="carpeta" ayuda="Un ZIP de hasta 50 MB con una imagen por producto, con el nombre que pusiste en la columna «imagen»." [error]="errorDe('imagenes')" (elegido)="imagenes.set($event); limpiar()" />
          @if (error(); as e) { @if (!e.campo) { <ap-alerta tono="error">{{ e.mensaje }}</ap-alerta> } }
          <div class="acciones">
            <ap-boton tipo="submit" variante="primario" icono="subir" [cargando]="!!enviando()">{{ enviando() ? 'Validando la planilla…' : 'Validar planilla' }}</ap-boton>
          </div>
        </form>
        <ap-nota-de-vista etiqueta="Qué columnas lleva la planilla">
          <ul class="columnas">
            @for (c of columnas; track c.clave) { <li><strong>{{ c.clave }}</strong>@if (c.obligatoria) { <span> (obligatoria)</span> }: {{ c.pide }}</li> }
          </ul>
        </ap-nota-de-vista>
      }
      @case (2) {
        @if (importacion(); as imp) {
          @if (imp.estado === 'LISTA') { <ap-alerta tono="ok">Todas las filas están bien. Revisalas y confirmá para crear {{ imp.filasValidas }} {{ imp.filasValidas === 1 ? 'producto' : 'productos' }} como borradores.</ap-alerta> }
          @else { <ap-alerta tono="aviso">Hay {{ imp.filasConError }} {{ imp.filasConError === 1 ? 'fila' : 'filas' }} con errores. Corregilas en la planilla y cargala de nuevo: no se crea nada hasta que todas estén bien.</ap-alerta> }
          <ap-vista-previa-de-importacion [importacion]="imp" />
          @if (error(); as e) { <ap-alerta tono="error">{{ e.mensaje }}</ap-alerta> }
          <div class="acciones">
            @if (imp.estado === 'LISTA') { <ap-boton variante="primario" icono="aprobar" [deshabilitado]="!!enviando()" (pulsado)="confirmando.set(true)">Crear {{ imp.filasValidas }} {{ imp.filasValidas === 1 ? 'producto' : 'productos' }}</ap-boton> }
            <ap-boton variante="fantasma" icono="cerrar" [cargando]="enviando() === 'descarte'" [deshabilitado]="!!enviando()" (pulsado)="descartar()">{{ imp.estado === 'LISTA' ? 'Descartar' : 'Descartar y cargar otra' }}</ap-boton>
          </div>
        }
      }
      @case (3) {
        <section class="tarjeta final" aria-labelledby="titulo-final">
          <h2 id="titulo-final">{{ importacion()?.filasValidas }} productos creados como borradores</h2>
          <p>Moderación los revisa antes de que se vean en la tienda. Cuando los aprueben, los publicás desde Productos.</p>
          <div class="acciones">
            <a class="enlace" routerLink="/productos">Ir a Productos</a>
            <ap-boton variante="fantasma" icono="subir" (pulsado)="reiniciar()">Importar otra planilla</ap-boton>
          </div>
        </section>
      }
    }
    @if (aviso(); as a) { <ap-alerta tono="info">{{ a }}</ap-alerta> }

    <ap-dialogo-de-confirmacion titulo="¿Crear los productos?" [descripcion]="'Se crean ' + (importacion()?.filasValidas ?? 0) + ' productos como borradores y pasan a moderación. La importación queda cerrada.'" [textoDeConfirmar]="'Crear ' + (importacion()?.filasValidas ?? 0) + ' productos'" [cargando]="enviando() === 'confirmacion'" [(abierto)]="confirmando" (confirmar)="confirmar()" />
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }
    .tarjeta { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    h2 { margin: 0; font: var(--t-titulo-3); color: var(--text); }
    .final p { margin: 0; color: var(--text-2); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s3); }
    .columnas { display: grid; gap: var(--s1); margin: 0; padding-left: var(--s4); }
    .enlace { display: inline-flex; align-items: center; min-height: var(--area-tactil); padding: 0 var(--s5); border-radius: var(--r-md); background: var(--verde-solido); color: var(--sobre-verde-solido); font: var(--t-boton); text-decoration: none; }
    .enlace:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class VistaDeImportacion {
  private readonly api = crearApiDelSocio()
  private readonly clave = new ClaveDeOperacion()
  protected readonly pasos = PASOS
  protected readonly columnas = COLUMNAS
  protected readonly planilla = signal<File | null>(null)
  protected readonly imagenes = signal<File | null>(null)
  protected readonly importacion = signal<Importacion | null>(null)
  protected readonly enviando = signal<false | 'carga' | 'confirmacion' | 'descarte'>(false)
  protected readonly confirmando = signal(false)
  protected readonly error = signal<ErrorDeFormulario<Campo> | null>(null)
  protected readonly aviso = signal<string | null>(null)
  protected readonly paso = computed(() => {
    const e = this.importacion()?.estado
    return e === 'CONFIRMADA' ? 3 : e === 'LISTA' || e === 'CON_ERRORES' ? 2 : 1
  })

  protected errorDe(campo: Campo): string | undefined {
    const e = this.error()
    return e?.campo === campo ? e.mensaje : undefined
  }

  protected limpiar(): void {
    this.error.set(null)
  }

  protected cargar(): void {
    if (this.enviando()) return
    const local = errorDePlanilla(this.planilla()) ? { campo: 'planilla' as const, mensaje: errorDePlanilla(this.planilla())! } : errorDeZip(this.imagenes()) ? { campo: 'imagenes' as const, mensaje: errorDeZip(this.imagenes())! } : null
    if (local) return this.error.set({ ...local, sinConfirmar: false })
    this.enviando.set('carga')
    this.aviso.set(null)
    this.api.cargarImportacion(this.planilla()!, this.imagenes(), this.clave.valor()).subscribe({
      next: (imp) => this.listo(imp),
      error: (e: ErrorTraducido) => {
        const traducido = e.estado === 413 ? { ...e, mensaje: 'La planilla supera 2 MB o el ZIP supera 50 MB. Reducilos y probá de nuevo.' } : e
        this.fallar(traducido, { 'AP-CU144-01': 'planilla' }, e.estado === 413 ? 'planilla' : undefined)
      },
    })
  }

  protected confirmar(): void {
    const imp = this.importacion()
    if (!imp || this.enviando()) return
    this.enviando.set('confirmacion')
    this.api.confirmarImportacion(imp.importacionId, this.clave.valor(`confirmar ${imp.importacionId}`)).subscribe({
      next: (r) => this.listo(r),
      error: (e: ErrorTraducido) => this.fallar(e, {}),
    })
  }

  protected descartar(): void {
    const imp = this.importacion()
    if (!imp || this.enviando()) return
    this.enviando.set('descarte')
    this.api.descartarImportacion(imp.importacionId, this.clave.valor(`descartar ${imp.importacionId}`)).subscribe({
      next: () => {
        this.listo(null)
        this.aviso.set('Descartamos la importación. No se creó ningún producto.')
      },
      error: (e: ErrorTraducido) => this.fallar(e, {}),
    })
  }

  protected reiniciar(): void {
    this.listo(null)
  }

  private listo(imp: Importacion | null): void {
    this.clave.cerrar()
    this.enviando.set(false)
    this.confirmando.set(false)
    this.error.set(null)
    this.importacion.set(imp)
    if (!imp) {
      this.planilla.set(null)
      this.imagenes.set(null)
    }
  }

  private fallar(e: ErrorTraducido, porCodigo: Partial<Record<string, Campo>>, campo?: Campo): void {
    this.clave.cerrar(e)
    this.enviando.set(false)
    this.confirmando.set(false)
    const traducido = errorDeFormulario({ ...e, mensaje: paraUnaPlanilla(e) }, porCodigo, ['planilla', 'imagenes'] as const)
    this.error.set(campo && !traducido.campo ? { ...traducido, campo } : traducido)
  }
}
