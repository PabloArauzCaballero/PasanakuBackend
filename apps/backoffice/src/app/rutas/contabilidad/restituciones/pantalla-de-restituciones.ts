import { afterNextRender, ChangeDetectionStrategy, Component, computed, type ElementRef, inject, Injector, signal, viewChild } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { montoComoSeVe } from '../../operacion/comun/como-se-ve'
import { restitucionesDe, type ActoDeRestitucion } from '../dominio/cu245-restituciones'
import { EstadosDePaginas } from '../listado/estados-de-paginas'
import { crearPaginasPorNumero, errorLeido } from '../listado/paginas-por-numero'
import { textosDelLibro } from '../textos-del-libro'
import { TarjetaDeRestitucion } from './tarjeta-de-restitucion'
import { textosRestituciones } from './textos'

const T = textosRestituciones
type Vista = keyof typeof T.filtros
const MOTIVO_MINIMO = 20

/** CU-245 · los reversos que no movieron plata: cuánto falta, qué se hizo, y registrar o autorizar el paso siguiente. */
@Component({
  selector: 'ap-pantalla-de-restituciones',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, CabeceraDePagina, Dialogo, EstadosDePaginas, EstadoVacio, ListaDeOpciones, TarjetaDeRestitucion],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina [eyebrow]="seccion" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <ap-lista-de-opciones [etiqueta]="t.ver" [opciones]="vistas" [(valor)]="vista" />
      <p #resultado class="aviso" role="status" tabindex="-1">{{ aviso() }}</p>
      <ap-estados-de-paginas [titulo]="t.titulo" [paginas]="paginas" [textoCargando]="t.cargando" [textoError]="t.error" [textoDenegado]="t.denegado">
        <ul>@for (r of paginas.filas(); track r.reversoId) { <li><ap-tarjeta-de-restitucion [restitucion]="r" (autorizar)="abrir($event, 'firma')" (rechazar)="abrir($event, 'rechazo')" (registrado)="terminar(t.dialogo.listo)" /></li> }</ul>
        <ap-estado-vacio vacio icono="verificado" [titulo]="t.vacio[vistaActual()]" [explicacion]="t.vacioExplica" />
      </ap-estados-de-paginas>
    </section>
    <ap-dialogo [titulo]="t.firma.titulo" [textoDeConfirmar]="t.firma.boton" [cargando]="enviando()" [(abierto)]="firmando" (confirmar)="firmar()">
      <p>{{ queSeFirma() }}</p>
      @if (rechazoDelServidor(); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
    </ap-dialogo>
    <ap-dialogo [titulo]="mio() ? t.rechazo.retiro : t.rechazo.titulo" [textoDeConfirmar]="mio() ? t.rechazo.botonRetiro : t.rechazo.boton" [destructivo]="true" [cargando]="enviando()" [(abierto)]="rechazando" (confirmar)="rechazar()">
      <ap-area-de-texto [etiqueta]="t.rechazo.motivo" [ayuda]="t.dialogo.ayudaMotivo" [maximo]="300" [(valor)]="motivo" [error]="faltaMotivo() ? t.dialogo.faltaMotivo : undefined" />
      @if (rechazoDelServidor(); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
    </ap-dialogo>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    ap-lista-de-opciones { max-width: 20rem; }
    p { margin: 0; }
    .aviso:empty { display: none; }
    ul { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); margin: 0; padding: 0; list-style: none; }
  `,
})
export class PantallaDeRestituciones {
  protected readonly seccion = textosDelLibro.seccion
  protected readonly t = T
  protected readonly vistas = (Object.keys(T.filtros) as Vista[]).map((valor) => ({ valor, texto: T.filtros[valor] }))
  protected readonly vista = signal<string>('abiertas')
  protected readonly vistaActual = computed((): Vista => (this.vista() in T.filtros ? (this.vista() as Vista) : 'todas'))
  protected readonly aviso = signal('')
  protected readonly firmando = signal(false)
  protected readonly rechazando = signal(false)
  protected readonly enviando = signal(false)
  protected readonly motivo = signal('')
  protected readonly faltaMotivo = signal(false)
  protected readonly rechazoDelServidor = signal<string | null>(null)
  private readonly elegido = signal<ActoDeRestitucion | null>(null)
  private readonly sesion = inject(Sesion)
  private readonly inyector = inject(Injector)
  private readonly resultado = viewChild.required<ElementRef<HTMLElement>>('resultado')
  private readonly servicio = restitucionesDe()
  private readonly filtros = computed((): Record<string, string> => ({ abiertas: { cerradas: 'false' }, cerradas: { cerradas: 'true' }, todas: {} })[this.vistaActual()] as Record<string, string>)
  protected readonly paginas = crearPaginasPorNumero(this.servicio.listar(), this.filtros, 10)
  protected readonly mio = computed(() => this.elegido()?.solicitadoPor === this.sesion.sujeto())
  protected readonly queSeFirma = computed(() => {
    const a = this.elegido()
    if (!a) return ''
    const importe = montoComoSeVe(a.importe)
    return a.tipo === 'ACUERDO' ? T.firma.acuerdo(importe) : T.firma.texto(T.tipos[a.tipo], importe)
  })

  constructor() {
    inject(ExplicadorDeVista).fijar(T.proposito)
  }

  protected abrir(a: ActoDeRestitucion, que: 'firma' | 'rechazo'): void {
    this.elegido.set(a)
    this.rechazoDelServidor.set(null)
    this.motivo.set('')
    this.faltaMotivo.set(false)
    ;(que === 'firma' ? this.firmando : this.rechazando).set(true)
  }

  protected firmar(): Promise<void> {
    return this.resolver((id) => this.servicio.autorizar(id), T.firma.listo)
  }

  protected async rechazar(): Promise<void> {
    this.faltaMotivo.set(this.motivo().trim().length < MOTIVO_MINIMO)
    if (!this.faltaMotivo()) await this.resolver((id) => this.servicio.rechazar(id, this.motivo().trim()), T.rechazo.listo)
  }

  /** Un acto por vez. Si falla, el diálogo queda abierto con el porqué y lo escrito no se pierde. */
  private async resolver(acto: (id: string) => Promise<unknown>, listo: string): Promise<void> {
    const a = this.elegido()
    if (!a || this.enviando()) return
    this.enviando.set(true)
    this.rechazoDelServidor.set(null)
    try {
      await acto(a.id)
      this.firmando.set(false)
      this.rechazando.set(false)
      this.terminar(listo)
    } catch (e) {
      this.rechazoDelServidor.set(errorLeido(e).mensaje)
    } finally {
      this.enviando.set(false)
    }
  }

  /** La lista se vuelve a leer —lo que falta lo dice el servidor— y el foco pasa a lo que se acaba de decir. */
  protected terminar(listo: string): void {
    this.aviso.set(listo)
    this.paginas.recargar()
    afterNextRender(() => this.resultado().nativeElement.focus(), { injector: this.inyector })
  }
}
