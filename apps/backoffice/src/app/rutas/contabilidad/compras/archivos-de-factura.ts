import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { claveDeIdempotencia } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'
import type { FacturaDeProveedor } from '../dominio/cu103-facturas'
import { archivosDe, crearDescargaDeArchivo, crearSubida, FORMATO, MAXIMO_DE_ARCHIVOS, motivoParaNoSubir, nombreDeDescarga, tamano, type ArchivoDeFactura } from '../dominio/cu212-archivos'
import { guardarArchivo } from '../estados/guardar-archivo'

/** CU-212 · Los archivos de una factura. Los sube Contabilidad; no se cambian ni se borran, y la pantalla lo dice antes. */
@Component({
  selector: 'ap-archivos-de-factura',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CajonLateral, ErrorDeEnvio, EstadoDePantalla, Fecha],
  template: `
    <ap-cajon-lateral [titulo]="'Archivos de la factura ' + factura().numeroFactura" [abierto]="true" (cerrado)="cerrada.emit()">
      <ap-error-de-envio [error]="fallo()" />
      <p class="hecho" role="status">{{ hecho() }}</p>
      <ap-estado-de-pantalla [recurso]="archivos" [vacio]="vacio" mensajeVacio="Todavía no tiene archivos" [explicacionVacio]="puedeSubir() ? 'Subí el PDF o la foto de la factura del proveedor.' : 'Cuando Contabilidad suba la factura del proveedor, se descarga desde acá.'" etiquetaDeCarga="Cargando los archivos" (reintentar)="archivos.reload()">
        <ol>
          @for (a of lista(); track a.archivoId; let i = $index) {
            <li>
              <span class="datos"><strong>Archivo {{ i + 1 }}</strong><span>{{ formato[a.tipoContenido] }} · {{ tamano(a.tamanoBytes) }}</span><ap-fecha [iso]="a.subidoEn" /></span>
              <ap-boton variante="secundario" icono="descargar" [cargando]="bajando() === a.archivoId" (pulsado)="descargar(a, i + 1)">Descargar el archivo {{ i + 1 }}</ap-boton>
            </li>
          }
        </ol>
      </ap-estado-de-pantalla>
      @if (puedeSubir()) {
        @if (lista().length >= maximo) { <p class="nota">Ya tiene cinco archivos, que es el máximo.</p> } @else {
          <div class="subida">
            <label for="archivo-de-factura">Archivo de la factura</label>
            <div class="selector">
              <input id="archivo-de-factura" type="file" accept="application/pdf,image/jpeg,image/png" [disabled]="subiendo()" [attr.aria-invalid]="!!error()" [attr.aria-describedby]="'archivo-de-factura-ayuda' + (error() ? ' archivo-de-factura-error' : '')" (change)="elegir($event)" />
              <span class="elegir" aria-hidden="true">Elegir archivo</span>
              <span class="nombre">{{ elegido()?.name ?? 'Ninguno elegido' }}</span>
            </div>
            @if (error(); as e) { <p class="error" id="archivo-de-factura-error" role="alert">{{ e }}</p> }
            <p class="nota" id="archivo-de-factura-ayuda">PDF, JPG o PNG de hasta 8 MB. Una vez subido no se cambia ni se borra.</p>
            <ap-boton variante="primario" icono="subir" [cargando]="subiendo()" [deshabilitado]="subiendo()" (pulsado)="subir()">Subir el archivo</ap-boton>
          </div>
        }
      } @else if (factura().estado === 'ANULADA') { <p class="nota">La factura está anulada: no recibe archivos nuevos.</p> }
    </ap-cajon-lateral>
  `,
  styles: `
    ol { display: grid; gap: var(--s3); margin: 0; padding: 0; list-style: none; }
    li { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: var(--s3); padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); }
    .datos { display: grid; gap: var(--s1); color: var(--text-2); }
    .datos strong { color: var(--text); }
    .subida { display: grid; justify-items: start; gap: var(--s2); margin-top: var(--s5); }
    label { font: var(--t-etiqueta); }
    .selector { position: relative; display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s3); width: 100%; }
    input { position: absolute; inset: 0; inline-size: 100%; block-size: 100%; opacity: 0; cursor: pointer; }
    .elegir { display: inline-flex; align-items: center; min-height: var(--area-tactil); padding: 0 var(--s4); border: var(--borde-fino) solid var(--borde-control); border-radius: var(--r-md); background: var(--surface); }
    input:focus-visible ~ .elegir { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .nombre { color: var(--text-2); overflow-wrap: anywhere; }
    .nota, .error, .hecho { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
    .error { color: var(--err-texto); }
    .hecho:not(:empty) { margin-bottom: var(--s3); }
  `,
})
export class ArchivosDeFactura {
  readonly factura = input.required<FacturaDeProveedor>()
  readonly cerrada = output<void>()
  private readonly sesion = inject(Sesion)
  protected readonly formato = FORMATO
  protected readonly maximo = MAXIMO_DE_ARCHIVOS
  protected readonly tamano = tamano
  protected readonly archivos = archivosDe(() => this.factura().facturaProveedorId)
  protected readonly vacio = (d: ArchivoDeFactura[]) => d.length === 0
  protected readonly lista = computed(() => (this.archivos.hasValue() ? this.archivos.value() : []))
  protected readonly puedeSubir = computed(() => this.factura().estado !== 'ANULADA' && this.archivos.hasValue() && this.sesion.puede('CONTABILIDAD_ERP_CUENTAS_POR_PAGAR'))
  protected readonly elegido = signal<File | null>(null)
  protected readonly error = signal<string | null>(null)
  protected readonly fallo = signal<ErrorTraducido | null>(null)
  protected readonly hecho = signal('')
  protected readonly subiendo = signal(false)
  protected readonly bajando = signal<string | null>(null)
  private readonly mandar = crearSubida()
  private readonly traer = crearDescargaDeArchivo()
  private clave = claveDeIdempotencia()

  protected elegir(evento: Event): void {
    const campo = evento.target as HTMLInputElement
    const archivo = campo.files?.[0] ?? null
    // Vacío para que elegir de nuevo el mismo archivo también avise.
    campo.value = ''
    if (!archivo) return
    this.clave = claveDeIdempotencia()
    this.elegido.set(archivo)
    this.error.set(motivoParaNoSubir(archivo))
  }

  protected subir(): void {
    const archivo = this.elegido()
    this.error.set(motivoParaNoSubir(archivo))
    if (this.subiendo() || !archivo || this.error()) return
    this.empezar()
    this.subiendo.set(true)
    this.mandar(this.factura().facturaProveedorId, archivo, this.clave).subscribe({
      next: () => {
        this.subiendo.set(false)
        this.elegido.set(null)
        this.hecho.set('El archivo quedó guardado.')
        this.archivos.reload()
      },
      // Lo elegido se conserva: reintentar no obliga a buscarlo de nuevo.
      error: (e: ErrorTraducido) => {
        this.subiendo.set(false)
        this.fallo.set(e)
      },
    })
  }

  protected descargar(a: ArchivoDeFactura, orden: number): void {
    if (this.bajando()) return
    this.empezar()
    this.bajando.set(a.archivoId)
    this.traer(this.factura().facturaProveedorId, a.archivoId).subscribe({
      next: (datos) => {
        this.bajando.set(null)
        this.hecho.set(guardarArchivo(datos, nombreDeDescarga(this.factura().numeroFactura, orden, a)) ? 'Archivo descargado.' : 'Este navegador no pudo guardar el archivo.')
      },
      error: (e: ErrorTraducido) => {
        this.bajando.set(null)
        this.fallo.set(e)
      },
    })
  }

  private empezar(): void {
    this.fallo.set(null)
    this.hecho.set('')
  }
}
