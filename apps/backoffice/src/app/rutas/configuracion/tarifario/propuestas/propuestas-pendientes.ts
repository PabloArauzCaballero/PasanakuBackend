import { ChangeDetectionStrategy, Component, computed, inject, output, signal, type OnInit } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { Sesion } from '../../../../nucleo/sesion'
import { crearPropuestasDeTarifario, type PaginaDePropuestas, type PropuestaDeTarifario } from '../dominio/propuestas-de-tarifario'
import { textosNuevaVersion } from '../nueva-version/textos'
import { textosPropuestas } from './textos'

/** CU-34 · La bandeja de propuestas de tarifario. Quien propuso la ve y no la decide; el servidor lo vuelve a exigir. */
@Component({
  selector: 'ap-propuestas-pendientes',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, Dialogo, DialogoDeConfirmacion],
  template: `
    <section class="bandeja" aria-labelledby="propuestas-titulo" [attr.aria-busy]="cargando()">
      <h2 id="propuestas-titulo">{{ t.titulo }}</h2>
      <p>{{ t.explicacion }}</p>
      @if (aviso()) { <ap-alerta tono="ok" role="status">{{ aviso() }}</ap-alerta> }
      @if (error(); as e) { <ap-alerta tono="error" role="alert">{{ e }}</ap-alerta> }
      @if (cargando()) { <p role="status">{{ t.cargando }}</p> }
      @else if (!error() && items().length === 0) { <p>{{ t.vacio }}</p> }
      <ul>
        @for (p of items(); track p.id) {
          <li>
            <strong>{{ p.codigo }} · {{ p.nombre }}</strong>
            <span>{{ t.detalle(tipos[p.tipoCambio], p.diasPreaviso, p.actaComite) }}</span>
            <span>{{ t.impacto(p.deltaIngresoEstimado, p.moneda, p.usuariosImpactados) }}</span>
            @if (p.propuestaPor === sesion.sujeto()) { <span>{{ t.mia }}</span> }
            @else if (puedeDecidir()) {
              <span class="acciones">
                <ap-boton variante="primario" tamano="sm" [deshabilitado]="enviando()" (pulsado)="pedirPublicacion(p)">{{ t.publicar }}</ap-boton>
                <ap-boton variante="secundario" tamano="sm" [deshabilitado]="enviando()" (pulsado)="pedirDevolucion(p)">{{ t.devolver }}</ap-boton>
              </span>
            }
          </li>
        }
      </ul>
      @if (cursor()) { <ap-boton variante="secundario" tamano="sm" [deshabilitado]="cargando()" (pulsado)="cargar(true)">{{ t.verMas }}</ap-boton> }
    </section>
    @if (aPublicar(); as p) {
      <ap-dialogo-de-confirmacion [titulo]="t.confirmarTitulo(p.nombre)" [descripcion]="t.confirmarDescripcion" [textoDeConfirmar]="t.publicar" [cargando]="enviando()" [(abierto)]="abierto" (confirmar)="publicar(p)" (cancelar)="cerrar()" />
    }
    @if (aDevolver(); as p) {
      <ap-dialogo [titulo]="t.devolverTitulo" [textoDeConfirmar]="t.devolver" [destructivo]="true" [cargando]="enviando()" [confirmarDeshabilitado]="enviando()" [(abierto)]="abierto" (confirmar)="devolver(p)" (cancelar)="cerrar()">
        <ap-area-de-texto [etiqueta]="t.motivo" [ayuda]="t.motivoAyuda" [maximo]="500" [error]="errorDeMotivo()" [deshabilitado]="enviando()" [(valor)]="motivo" />
      </ap-dialogo>
    }
  `,
  styles: `
    .bandeja { display: grid; gap: var(--s3); min-width: 0; }
    h2, p { margin: 0; }
    ul { display: grid; gap: var(--s3); margin: 0; padding: 0; list-style: none; }
    li { display: grid; gap: var(--s1); overflow-wrap: anywhere; }
    .acciones { display: flex; gap: var(--s2); flex-wrap: wrap; }
  `,
})
export class PropuestasPendientes implements OnInit {
  protected readonly t = textosPropuestas
  protected readonly tipos = textosNuevaVersion.tipos
  protected readonly sesion = inject(Sesion)
  private readonly api = crearPropuestasDeTarifario()
  /** Se publicó una: la pantalla recarga el historial. */
  readonly publicada = output<void>()
  protected readonly puedeDecidir = computed(() => this.sesion.puede('TARIFARIO_PUBLICAR'))
  protected readonly items = signal<PropuestaDeTarifario[]>([])
  protected readonly cursor = signal<{ antesDe: string; antesDeId: string } | null>(null)
  protected readonly cargando = signal(false)
  protected readonly enviando = signal(false)
  protected readonly aviso = signal('')
  protected readonly error = signal('')
  protected readonly aPublicar = signal<PropuestaDeTarifario | null>(null)
  protected readonly aDevolver = signal<PropuestaDeTarifario | null>(null)
  protected readonly abierto = signal(false)
  protected readonly motivo = signal('')
  protected readonly errorDeMotivo = signal('')

  ngOnInit(): void {
    this.cargar()
  }

  cargar(mas = false): void {
    this.cargando.set(true)
    this.error.set('')
    this.api.pendientes(mas ? (this.cursor() ?? undefined) : undefined).subscribe({
      next: (p: PaginaDePropuestas) => {
        this.items.update((antes) => (mas ? [...antes, ...p.items] : p.items))
        this.cursor.set(p.proximoAntesDe && p.proximoAntesDeId ? { antesDe: p.proximoAntesDe, antesDeId: p.proximoAntesDeId } : null)
        this.cargando.set(false)
      },
      error: (e: ErrorTraducido) => {
        this.error.set(e.mensaje)
        this.cargando.set(false)
      },
    })
  }

  protected pedirPublicacion(p: PropuestaDeTarifario): void {
    this.aviso.set('')
    this.aPublicar.set(p)
    this.abierto.set(true)
  }

  protected pedirDevolucion(p: PropuestaDeTarifario): void {
    this.aviso.set('')
    this.motivo.set('')
    this.errorDeMotivo.set('')
    this.aDevolver.set(p)
    this.abierto.set(true)
  }

  protected cerrar(): void {
    this.abierto.set(false)
    this.aPublicar.set(null)
    this.aDevolver.set(null)
  }

  protected publicar(p: PropuestaDeTarifario): void {
    this.decidir(this.api.publicar(p.id), this.t.publicada(p.nombre), true)
  }

  protected devolver(p: PropuestaDeTarifario): void {
    const motivo = this.motivo().trim()
    if (motivo.length < 3) return this.errorDeMotivo.set(this.t.motivoCorto)
    this.decidir(this.api.devolver(p.id, motivo), this.t.devuelta(p.nombre), false)
  }

  private decidir(pedido: ReturnType<typeof this.api.publicar>, aviso: string, esPublicacion: boolean): void {
    if (this.enviando()) return
    this.enviando.set(true)
    pedido.subscribe({
      next: () => {
        this.enviando.set(false)
        this.cerrar()
        this.aviso.set(aviso)
        if (esPublicacion) this.publicada.emit()
        this.cargar()
      },
      error: (e: ErrorTraducido) => {
        this.enviando.set(false)
        this.cerrar()
        this.cargar()
        this.error.set(textosNuevaVersion.errores[e.codigo ?? ''] ?? e.mensaje)
      },
    })
  }
}
