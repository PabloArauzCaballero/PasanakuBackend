import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { Casilla } from '@aportaya/ui/casilla/casilla'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { ErrorDeEnvio, type ErrorParaVista } from '@aportaya/ui/error-de-envio/error-de-envio'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { ListaDeOpciones, type Opcion } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { Paginacion } from '@aportaya/ui/paginacion/paginacion'
import type { EntradaAvisoDeUmbral, PaginaDeAvisosDeUmbral } from 'clientes/angular/auditoria'
import { importe, METAS_POR_PAGINA, MetasYUmbrales, nombreDeUnidad, recursoUmbrales, UNIDADES } from '../dominio/metas'
import { errorParaVista } from '../dominio/tableros-propios'
import { nombreDe } from '../propios/armado'
import { textosMetas } from './textos'

/** CU-98, D4 · el umbral de cada persona, uno por indicador: guardar otra vez lo cambia. Cuándo cruzó se ve acá y llega por correo. */
@Component({
  selector: 'ap-avisos-de-umbral',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Campo, Casilla, ChipEstado, ErrorDeEnvio, EstadoDePantalla, ListaDeOpciones, Paginacion],
  template: `
    <section aria-labelledby="titulo-umbrales">
      <h2 id="titulo-umbrales">{{ t.titulo }}</h2>
      <form (submit)="$event.preventDefault(); guardar()" novalidate>
        <ap-lista-de-opciones [etiqueta]="comun.indicador" [opciones]="indicadores()" [(valor)]="codigo" [error]="intentado() && !codigo() ? comun.faltaIndicador : undefined" />
        <ap-lista-de-opciones [etiqueta]="t.sentido" [opciones]="sentidos" [(valor)]="sentido" />
        <ap-campo [etiqueta]="t.valor" modoDeEntrada="decimal" [(valor)]="valor" [error]="intentado() && !numero() ? comun.faltaValor : undefined" />
        <ap-lista-de-opciones [etiqueta]="comun.unidad" [opciones]="unidades" [(valor)]="unidad" [error]="intentado() && !unidad() ? comun.faltaUnidad : undefined" />
        <ap-casilla [marcada]="activo()" (marcadaChange)="activo.set($event)">{{ t.activo }}</ap-casilla>
        <ap-boton tipo="submit" variante="primario" [cargando]="guardando()" [deshabilitado]="guardando()">{{ t.guardar }}</ap-boton>
      </form>
      <ap-error-de-envio [error]="error()" />
      <p role="status">{{ aviso() }}</p>
      <ap-estado-de-pantalla [recurso]="umbrales" [vacio]="ninguno" [mensajeVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [etiquetaDeCarga]="t.cargando" (reintentar)="umbrales.reload()">
        @if (umbrales.hasValue()) {
          <ul>
            @for (u of umbrales.value().items; track u.codigo) {
              <li [attr.data-umbral]="u.codigo">
                <h3>{{ nombre(u.codigo) }}</h3>
                <p>{{ u.sentido === 'SOBRE' ? t.sobre : t.bajo }} {{ u.umbral }} · {{ deUnidad(u.unidad) }}</p>
                @if (!u.activo) { <ap-chip-estado tono="neutro">{{ t.apagado }}</ap-chip-estado> }
                <p>{{ u.ultimoAvisoDia ? t.ultimo(u.ultimoAvisoDia, u.ultimoAvisoPeriodo ?? '') : t.sinAvisos }}</p>
              </li>
            }
          </ul>
          @if (umbrales.value().total > porPagina) {
            <ap-paginacion [etiqueta]="t.paginacion" [(pagina)]="pagina" [totalDeFilas]="umbrales.value().total" [porPagina]="porPagina" nombreDeRegistros="avisos" />
          }
        }
      </ap-estado-de-pantalla>
    </section>
  `,
  styleUrl: './seccion.css',
})
export class AvisosDeUmbral {
  readonly indicadores = input.required<readonly Opcion[]>()
  protected readonly comun = textosMetas
  protected readonly t = textosMetas.umbrales
  protected readonly unidades = UNIDADES
  protected readonly sentidos = [
    { valor: 'SOBRE', texto: textosMetas.umbrales.sobre },
    { valor: 'BAJO', texto: textosMetas.umbrales.bajo },
  ]
  protected readonly nombre = nombreDe
  protected readonly deUnidad = nombreDeUnidad
  protected readonly porPagina = METAS_POR_PAGINA
  protected readonly pagina = signal(1)
  protected readonly umbrales = recursoUmbrales(this.pagina)
  protected readonly ninguno = (p: PaginaDeAvisosDeUmbral) => p.total === 0
  private readonly remoto = inject(MetasYUmbrales)

  protected readonly codigo = signal('')
  protected readonly sentido = signal('SOBRE')
  protected readonly unidad = signal('')
  protected readonly valor = signal('')
  protected readonly activo = signal(true)
  protected readonly numero = computed(() => importe(this.valor()))
  protected readonly intentado = signal(false)
  protected readonly guardando = signal(false)
  protected readonly error = signal<ErrorParaVista | null>(null)
  protected readonly aviso = signal('')

  protected async guardar(): Promise<void> {
    this.intentado.set(true)
    const umbral = this.numero()
    if (this.guardando() || !this.codigo() || !this.unidad() || !umbral) return
    this.guardando.set(true)
    this.error.set(null)
    this.aviso.set('')
    try {
      await this.remoto.configurar(this.codigo(), { unidad: this.unidad(), sentido: (this.sentido() === 'BAJO' ? 'BAJO' : 'SOBRE') as EntradaAvisoDeUmbral['sentido'], umbral, activo: this.activo() })
      this.aviso.set(this.t.guardado)
      this.intentado.set(false)
      this.umbrales.reload()
    } catch (e) {
      this.error.set(errorParaVista(e))
    } finally {
      this.guardando.set(false)
    }
  }
}
