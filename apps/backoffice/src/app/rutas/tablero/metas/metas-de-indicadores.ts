import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { ErrorDeEnvio, type ErrorParaVista } from '@aportaya/ui/error-de-envio/error-de-envio'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { ListaDeOpciones, type Opcion } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { Paginacion } from '@aportaya/ui/paginacion/paginacion'
import type { Meta, PaginaDeMetas } from 'clientes/angular/auditoria'
import { Sesion } from '../../../nucleo/sesion'
import { esPeriodo, importe, METAS_POR_PAGINA, MetasYUmbrales, nombreDeUnidad, recursoMetas, UNIDADES } from '../dominio/metas'
import { errorParaVista } from '../dominio/tableros-propios'
import { nombreDe } from '../propios/armado'
import { textosMetas } from './textos'

/** CU-98, D1 · las metas: se proponen antes de que empiece el período y las aprueba otra persona. El permiso lo exige el servidor. */
@Component({
  selector: 'ap-metas-de-indicadores',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Campo, ChipEstado, DialogoDeConfirmacion, ErrorDeEnvio, EstadoDePantalla, ListaDeOpciones, Paginacion],
  template: `
    <section aria-labelledby="titulo-metas">
      <h2 id="titulo-metas">{{ t.titulo }}</h2>
      @if (puedeProponer) {
        <form (submit)="$event.preventDefault(); proponer()" novalidate>
          <ap-lista-de-opciones [etiqueta]="comun.indicador" [opciones]="indicadores()" [(valor)]="codigo" [error]="intentado() && !codigo() ? comun.faltaIndicador : undefined" />
          <ap-lista-de-opciones [etiqueta]="comun.unidad" [opciones]="unidades" [(valor)]="unidad" [error]="intentado() && !unidad() ? comun.faltaUnidad : undefined" />
          <ap-campo [etiqueta]="comun.periodo" [ayuda]="comun.ayudaPeriodo" [(valor)]="periodo" [error]="intentado() && !periodoValido() ? comun.faltaPeriodo : undefined" />
          <ap-campo [etiqueta]="t.valor" modoDeEntrada="decimal" [(valor)]="valor" [error]="intentado() && !numero() ? comun.faltaValor : undefined" />
          <ap-boton tipo="submit" variante="primario" [cargando]="guardando()" [deshabilitado]="guardando()">{{ t.proponer }}</ap-boton>
        </form>
      }
      <ap-error-de-envio [error]="error()" />
      <p role="status">{{ aviso() }}</p>
      <ap-estado-de-pantalla [recurso]="metas" [vacio]="ninguna" [mensajeVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [etiquetaDeCarga]="t.cargando" (reintentar)="metas.reload()">
        @if (metas.hasValue()) {
          <ul>
            @for (m of metas.value().items; track m.id) {
              <li [attr.data-meta]="m.id">
                <h3>{{ nombre(m.codigo) }} · {{ m.periodo }}</h3>
                <p>{{ m.valor }} · {{ deUnidad(m.unidad) }}</p>
                <ap-chip-estado [tono]="m.aprobada ? 'ok' : 'neutro'">{{ m.aprobada ? t.aprobada : t.pendiente }}</ap-chip-estado>
                @if (!m.aprobada && puedeAprobar) {
                  @if (m.propia) {
                    <p>{{ t.propia }}</p>
                  } @else {
                    <ap-boton tamano="sm" [deshabilitado]="guardando()" (pulsado)="porAprobar.set(m)">{{ t.aprobar }}</ap-boton>
                  }
                }
              </li>
            }
          </ul>
          @if (metas.value().total > porPagina) {
            <ap-paginacion [etiqueta]="t.paginacion" [(pagina)]="pagina" [totalDeFilas]="metas.value().total" [porPagina]="porPagina" nombreDeRegistros="metas" />
          }
        }
      </ap-estado-de-pantalla>
      <ap-dialogo-de-confirmacion [titulo]="t.confirmar" [textoDeConfirmar]="t.aprobar" [descripcion]="queVaAPasar()" [abierto]="!!porAprobar()" (abiertoChange)="$event || porAprobar.set(null)" (cancelar)="porAprobar.set(null)" (confirmar)="aprobar()" />
    </section>
  `,
  styleUrl: './seccion.css',
})
export class MetasDeIndicadores {
  readonly indicadores = input.required<readonly Opcion[]>()
  protected readonly comun = textosMetas
  protected readonly t = textosMetas.metas
  protected readonly unidades = UNIDADES
  protected readonly nombre = nombreDe
  protected readonly deUnidad = nombreDeUnidad
  protected readonly porPagina = METAS_POR_PAGINA
  protected readonly pagina = signal(1)
  protected readonly metas = recursoMetas(this.pagina)
  protected readonly ninguna = (p: PaginaDeMetas) => p.total === 0
  protected readonly puedeProponer = inject(Sesion).puede('TABLERO_COMPARTIR')
  protected readonly puedeAprobar = inject(Sesion).puede('TABLERO_META_APROBAR')
  private readonly remoto = inject(MetasYUmbrales)

  protected readonly codigo = signal('')
  protected readonly unidad = signal('')
  protected readonly periodo = signal('')
  protected readonly valor = signal('')
  protected readonly numero = computed(() => importe(this.valor()))
  protected readonly periodoValido = computed(() => esPeriodo(this.periodo()))
  protected readonly intentado = signal(false)
  protected readonly guardando = signal(false)
  protected readonly error = signal<ErrorParaVista | null>(null)
  protected readonly aviso = signal('')
  protected readonly porAprobar = signal<Meta | null>(null)
  protected readonly queVaAPasar = computed(() => {
    const m = this.porAprobar()
    return m ? this.t.queVaAPasar(nombreDe(m.codigo), `${m.valor} (${nombreDeUnidad(m.unidad)})`, m.periodo) : ''
  })

  protected proponer(): Promise<void> {
    this.intentado.set(true)
    const valor = this.numero()
    if (!this.codigo() || !this.unidad() || !this.periodoValido() || !valor) return Promise.resolve()
    return this.hacer(async () => {
      await this.remoto.proponer({ codigo: this.codigo(), unidad: this.unidad(), periodo: this.periodo().trim(), valor })
      this.aviso.set(this.t.propuesta)
    })
  }

  protected aprobar(): Promise<void> {
    const m = this.porAprobar()
    if (!m) return Promise.resolve()
    this.porAprobar.set(null)
    return this.hacer(async () => void (await this.remoto.aprobar(m)))
  }

  /** Lo escrito no se toca: ante un fallo queda para reintentar. La lista se vuelve a pedir siempre, por si cambió. */
  private async hacer(que: () => Promise<void>): Promise<void> {
    if (this.guardando()) return
    this.guardando.set(true)
    this.error.set(null)
    this.aviso.set('')
    try {
      await que()
      this.intentado.set(false)
    } catch (e) {
      this.error.set(errorParaVista(e))
    } finally {
      this.guardando.set(false)
      this.metas.reload()
    }
  }
}
