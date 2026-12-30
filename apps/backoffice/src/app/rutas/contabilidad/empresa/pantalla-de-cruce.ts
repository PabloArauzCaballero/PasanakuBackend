import { HttpClient } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { GATEWAY } from '../../../nucleo/gateway'
import { Sesion } from '../../../nucleo/sesion'
import { contextoConClave, textoDeImporte } from '../dominio/contrato-erp'
import { crearConsulta } from './consulta'
import { aFilaDeCruce, aFilaSinLinea, type Cruce, type Extracto, type FilaDeCruce, type FilaSinLinea } from './cruce'
import { DibujarConsulta } from './dibujar-consulta'

const PROPOSITO = 'Compara el extracto del banco de la empresa con el libro. Solo propone: no asienta ni paga.'
const CABECERA = 'fecha;referencia;descripcion;ingreso;egreso'

/** Carga del extracto por archivo y propuesta de cruce. */
@Component({
  selector: 'ap-pantalla-de-cruce',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, DibujarConsulta, TablaDeDatos],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Contabilidad" titulo="Cruce con el banco" [descripcion]="proposito" />
      @if (puedeCargar) {
        <div class="carga">
          <label>Moneda <select [value]="moneda()" (change)="moneda.set($any($event.target).value)"><option value="BOB">BOB</option><option value="USD">USD</option></select></label>
          <label>Archivo del banco <input type="file" accept=".csv,text/csv" [disabled]="enviando()" (change)="cargar($event)" /></label>
          <small>Separado por punto y coma, con la cabecera: {{ cabecera }}</small>
        </div>
      }
      @if (aviso(); as a) { <ap-alerta tono="ok">{{ a }}</ap-alerta> }
      @if (fallo(); as f) { <ap-alerta tono="error">{{ f }}</ap-alerta> }
      <ap-dibujar-consulta [consulta]="extractos.estado()" nombre="los extractos" [vacia]="lista().length === 0" tituloVacio="Todavía no se cargó ningún extracto." explicacionVacio="Cargá el archivo del banco para ver las propuestas." (reintentar)="pedirExtractos()">
        <div class="lista">
          @for (e of lista(); track e.extractoId) {
            <ap-boton [presionado]="elegido() === e.extractoId" (pulsado)="ver(e.extractoId)">{{ e.desde }} a {{ e.hasta }} · {{ e.moneda }} · {{ e.lineas }} movimientos</ap-boton>
          }
        </div>
      </ap-dibujar-consulta>
      <ap-dibujar-consulta [consulta]="cruce.estado()" nombre="el cruce" (reintentar)="ver(elegido()!)">
        @if (datos(); as d) {
          <p>Saldo según el libro: inicial {{ importe(d.saldoInicialSegunMayor) }} · final {{ importe(d.saldoFinalSegunMayor) }}</p>
          <ap-tabla-de-datos titulo="Movimientos del banco" densidad="compacta" [columnas]="columnas" [filas]="filas()" [identidad]="identidad" />
          <ap-tabla-de-datos titulo="En el libro y no en el extracto" densidad="compacta" [columnas]="columnasSinLinea" [filas]="sinLinea()" [identidad]="identidad" />
        }
      </ap-dibujar-consulta>
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .carga, .lista { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s3); }
    select, input { font: inherit; color: inherit; background: transparent; max-width: 100%; }
  `,
})
export class PantallaDeCruce {
  private readonly http = inject(HttpClient)
  private readonly gateway = inject(GATEWAY)
  protected readonly puedeCargar = inject(Sesion).puede('CONTABILIDAD_ERP_EXTRACTO')
  protected readonly proposito = PROPOSITO
  protected readonly cabecera = CABECERA
  protected readonly importe = textoDeImporte
  protected readonly moneda = signal('BOB')
  protected readonly enviando = signal(false)
  protected readonly aviso = signal<string | null>(null)
  protected readonly fallo = signal<string | null>(null)
  protected readonly elegido = signal<string | null>(null)
  protected readonly extractos = crearConsulta<{ items: Extracto[] }>()
  protected readonly cruce = crearConsulta<Cruce>()
  protected readonly lista = computed(() => {
    const e = this.extractos.estado()
    return e.tipo === 'lista' ? e.datos.items : []
  })
  protected readonly datos = computed(() => {
    const e = this.cruce.estado()
    return e.tipo === 'lista' ? e.datos : null
  })
  protected readonly filas = computed(() => (this.datos()?.lineas ?? []).map(aFilaDeCruce))
  protected readonly sinLinea = computed(() => (this.datos()?.movimientosSinLinea ?? []).map(aFilaSinLinea))
  protected readonly identidad = (f: { id: string }) => f.id
  protected readonly columnas: Columna<FilaDeCruce>[] = [
    { clave: 'fecha', titulo: 'Fecha' },
    { clave: 'descripcion', titulo: 'Descripción' },
    { clave: 'sentido', titulo: 'Sentido' },
    { clave: 'importe', titulo: 'Importe', numerica: true },
    { clave: 'situacion', titulo: 'Propuesta' },
    { clave: 'detalle', titulo: 'Con qué' },
  ]
  protected readonly columnasSinLinea: Columna<FilaSinLinea>[] = [
    { clave: 'fecha', titulo: 'Fecha' },
    { clave: 'sentido', titulo: 'Sentido' },
    { clave: 'importe', titulo: 'Importe', numerica: true },
    { clave: 'id', titulo: 'Asiento', mono: true },
  ]

  constructor() {
    inject(ExplicadorDeVista).fijar(PROPOSITO)
    this.pedirExtractos()
  }

  protected pedirExtractos(): void {
    this.extractos.pedir('/erp/banco/extractos')
  }

  protected ver(extractoId: string): void {
    this.elegido.set(extractoId)
    this.cruce.pedir(`/erp/banco/extractos/${extractoId}/cruce`)
  }

  protected async cargar(e: Event): Promise<void> {
    const input = e.target as HTMLInputElement
    const archivo = input.files?.[0]
    if (!archivo || this.enviando()) return
    this.enviando.set(true)
    this.aviso.set(null)
    this.fallo.set(null)
    const contenido = await archivo.text()
    input.value = ''
    this.http.post<{ extractoId: string; lineas: number }>(`${this.gateway}/erp/banco/extractos`, { moneda: this.moneda(), contenido }, { context: contextoConClave() }).subscribe({
      next: (s) => {
        this.enviando.set(false)
        this.aviso.set(`Extracto cargado: ${s.lineas} movimientos.`)
        this.pedirExtractos()
        this.ver(s.extractoId)
      },
      error: (x: ErrorTraducido) => {
        this.enviando.set(false)
        this.fallo.set(x.mensaje)
      },
    })
  }
}
