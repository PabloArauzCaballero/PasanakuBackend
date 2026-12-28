import { CabeceraDeSeccion } from '@aportaya/ui/cabecera-de-seccion/cabecera-de-seccion'
import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { SelectorSegmentado } from '@aportaya/ui/selector-segmentado/selector-segmentado'
import type { ErrorTraducido } from '../../../nucleo/errores'
import {
  crearEjecutarReporte,
  JUSTIFICACION_MAXIMA,
  JUSTIFICACION_MINIMA,
  type DefinicionDeReporteEnLista,
  type EntradaReporte,
  type ParametroEsperado,
  type SalidaReporte,
} from '../dominio/cu58-reportes'
import { textosConfiguracion } from '../textos'
import { ArchivoDelReporte } from './archivo-del-reporte'

/**
 * CU-58 · Ejecutar un reporte del catálogo. Un campo por cada `parametrosEsperados` de la definición (su lista blanca:
 * nada más se manda) y la justificación si tiene datos sensibles. El servidor vuelve a validar todo y
 * exige el `permisoRequerido`; esto solo evita mandar algo que siempre fallaría.
 *
 * Con un reporte no sensible ofrece el archivo en CSV o PDF. El de datos sensibles va cifrado y todavía no se entrega.
 */
@Component({
  selector: 'ap-formulario-de-ejecucion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDeSeccion, Alerta, AreaDeTexto, ArchivoDelReporte, Boton, Campo, SelectorSegmentado],
  template: `
    <section class="tarjeta" [attr.aria-label]="t.ejecutarTitulo(definicion().nombre)">
      <ap-cabecera-de-seccion [titulo]="t.ejecutarTitulo(definicion().nombre)" />
      @if (salida(); as s) {
        <ap-alerta tono="ok">
          {{ t.resultado(s.estado, s.filasGeneradas) }}
          <p class="huella">{{ t.huella }}: <code>{{ s.hashResultado }}</code></p>
        </ap-alerta>
        @if (s.exportacionId && !definicion().contieneDatosSensibles) {
          <ap-archivo-del-reporte [exportacionId]="s.exportacionId" [formato]="formatoPedido()" />
        }
      }
      @if (error(); as e) {
        <ap-alerta tono="error">
          {{ e.mensaje }}
          @if (e.trazaId) { <p class="huella">{{ ID_DE_PETICION }}: <code>{{ e.trazaId }}</code></p> }
          @if (e.codigo) { <p class="huella">{{ CODIGO }}: <code>{{ e.codigo }}</code></p> }
        </ap-alerta>
      }
      <form (submit)="$event.preventDefault(); enviar()" novalidate>
        @for (p of parametros(); track p.nombre) {
          <ap-campo
            [etiqueta]="p.nombre + (p.obligatorio ? '' : ' ' + t.opcional)"
            [tipo]="p.tipo === 'FECHA' ? 'date' : 'text'"
            [error]="errores()[p.nombre] ?? ''"
            [deshabilitado]="enviando()"
            [valor]="valores()[p.nombre] ?? ''"
            (valorChange)="poner(p.nombre, $event)"
          />
        } @empty {
          <p class="ayuda">{{ t.sinParametros }}</p>
        }
        @if (definicion().contieneDatosSensibles) {
          <ap-area-de-texto [etiqueta]="t.justificacion" [ayuda]="t.justificacionAyuda" [maximo]="maximo" [error]="errorDeJustificacion()" [deshabilitado]="enviando()" [(valor)]="justificacion" />
        }
        @if (definicion().contieneDatosSensibles) {
          <p class="ayuda">{{ t.archivoSensible }}</p>
        } @else {
          <ap-selector-segmentado [etiqueta]="t.formato" [segmentos]="t.formatos" [(elegido)]="formato" />
        }
        <div class="acciones">
          <ap-boton variante="primario" tipo="submit" [cargando]="enviando()" [deshabilitado]="enviando()">{{ enviando() ? t.enviando : t.enviar }}</ap-boton>
          <ap-boton variante="secundario" [deshabilitado]="enviando()" (pulsado)="cerrar.emit()">{{ t.cancelar }}</ap-boton>
        </div>
      </form>
    </section>
  `,
  styles: `
    .tarjeta { display: grid; gap: var(--s3); padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    form { display: grid; gap: var(--s3); }
    .ayuda { margin: 0; color: var(--text-2); }
    .huella { margin: var(--s1) 0 0; overflow-wrap: anywhere; }
    .acciones { display: flex; gap: var(--s2); flex-wrap: wrap; }
  `,
})
export class FormularioDeEjecucion {
  protected readonly t = textosConfiguracion.reportes
  /** Shown with every failed run so support can find it in the logs; the raw backend text never is. */
  protected readonly ID_DE_PETICION = 'ID de petición'
  protected readonly CODIGO = 'Código'
  protected readonly maximo = JUSTIFICACION_MAXIMA

  readonly definicion = input.required<DefinicionDeReporteEnLista>()
  readonly ejecutada = output<SalidaReporte>()
  readonly cerrar = output<void>()

  private readonly ejecutar = crearEjecutarReporte()
  protected readonly parametros = computed<ParametroEsperado[]>(() => this.definicion().parametrosEsperados ?? [])
  protected readonly valores = signal<Record<string, string>>({})
  protected readonly errores = signal<Record<string, string>>({})
  protected readonly justificacion = signal('')
  protected readonly errorDeJustificacion = signal('')
  protected readonly enviando = signal(false)
  protected readonly salida = signal<SalidaReporte | null>(null)
  protected readonly error = signal<ErrorTraducido | null>(null)

  protected readonly formato = signal('')
  /** El formato con el que se pidió la ejecución que se muestra, no el que está marcado ahora. */
  protected readonly formatoPedido = signal('')

  protected poner(nombre: string, valor: string): void {
    this.valores.update((v) => ({ ...v, [nombre]: valor }))
  }

  protected enviar(): void {
    if (this.enviando()) return
    const errores: Record<string, string> = {}
    const parametros: Record<string, string> = {}
    for (const p of this.parametros()) {
      const valor = (this.valores()[p.nombre] ?? '').trim()
      if (valor) parametros[p.nombre] = valor
      else if (p.obligatorio) errores[p.nombre] = this.t.faltaParametro
    }
    this.errores.set(errores)
    const justificacion = this.justificacion().trim()
    const sensible = this.definicion().contieneDatosSensibles
    this.errorDeJustificacion.set(
      !sensible ? '' : justificacion.length < JUSTIFICACION_MINIMA ? this.t.justificacionCorta : justificacion.length > JUSTIFICACION_MAXIMA ? this.t.justificacionLarga : '',
    )
    if (Object.keys(errores).length || this.errorDeJustificacion()) return

    this.enviando.set(true)
    this.error.set(null)
    this.salida.set(null)
    const formato = sensible ? '' : this.formato()
    this.formatoPedido.set(formato)
    this.ejecutar(this.definicion().definicionId, {
      parametros,
      ...(sensible ? { justificacion } : {}),
      ...(formato ? { formato: formato as EntradaReporte['formato'] } : {}),
    }).subscribe({
      next: (s) => {
        this.enviando.set(false)
        this.salida.set(s)
        this.ejecutada.emit(s)
      },
      error: (e: ErrorTraducido) => {
        this.enviando.set(false)
        this.error.set(e)
      },
    })
  }
}
