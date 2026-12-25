import { afterNextRender, ChangeDetectionStrategy, Component, computed, type ElementRef, inject, Injector, input, output, signal, viewChild } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import type { PedidoDeReverso } from 'clientes/angular/nucleo-financiero/model/pedidoDeReverso'
import { mensajeDe } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { textosPorAutorizar } from '../../operacion/por-autorizar/textos'
import { devolucionesDe } from '../dominio/cu14-devoluciones'
import { errorLeido } from '../listado/paginas-por-numero'
import { textosDevoluciones } from './textos'

const T = textosDevoluciones.pedir
const MOTIVO_MINIMO = 20
const TIPOS = ['ERROR_OPERATIVO', 'ANULACION', 'CONTRACARGO', 'ORDEN_AUTORIDAD']
/** Lo que el servidor contestaría si igual se pide: el mismo texto, dicho antes. */
const IMPEDIMENTOS: Readonly<Record<string, string>> = {
  COMPRA_ENTREGADA: mensajeDe('AP-CU14-11', 422),
  PAGO_CON_QR: mensajeDe('AP-CU14-12', 422),
  CUOTA_CON_QR: mensajeDe('AP-CU14-13', 422),
  YA_DEVUELTA: T.yaDevuelta,
  YA_PEDIDO: T.yaPedido,
}

/** CU-14, primer acto, desde la operación del libro. Pide; no autoriza ni mueve plata. Lo que no se puede pedir dice por qué. */
@Component({
  selector: 'ap-pedir-reverso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, Dialogo, ListaDeOpciones, RouterLink],
  template: `
    @if (listo()) {
      <p #resultado class="listo" role="status" tabindex="-1">{{ t.listo }} <a class="enlace" routerLink="/contabilidad/devoluciones">{{ t.seguir }}</a></p>
    } @else if (puede()) {
      @if (impedimento(); as motivo) {
        <ap-alerta tono="info" [titulo]="t.noSePuede">{{ motivo }}</ap-alerta>
      } @else {
        <ap-boton variante="secundario" (pulsado)="abrir()">{{ t.boton }}</ap-boton>
        <ap-dialogo [titulo]="t.titulo" [textoDeConfirmar]="t.confirmar" [cargando]="enviando()" [hayCambiosSinGuardar]="hayCambios()" [(abierto)]="abierto" (confirmar)="pedir()">
          <div class="campos">
            <p>{{ t.explica }}</p>
            <ap-lista-de-opciones [etiqueta]="t.tipo" [opciones]="tipos" [(valor)]="tipo" [error]="reviso() && !tipo() ? t.faltaTipo : undefined" />
            <ap-area-de-texto [etiqueta]="t.motivo" [ayuda]="t.ayuda" [maximo]="300" [(valor)]="motivo" [error]="reviso() && corto() ? t.faltaMotivo : undefined" />
            @if (error(); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
          </div>
        </ap-dialogo>
      }
    }
  `,
  styleUrl: '../asientos/enlace.css',
  styles: `
    :host { display: block; min-width: 0; }
    :host:empty { display: none; }
    .campos { display: grid; gap: var(--s4); }
    p { margin: 0; }
    .listo { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); }
  `,
})
export class PedirReverso {
  readonly pedido = input.required<PedidoDeReverso>()
  readonly hecho = output<void>()
  protected readonly t = T
  protected readonly tipos = TIPOS.map((valor) => ({ valor, texto: textosPorAutorizar.motivos[valor] ?? valor }))
  protected readonly abierto = signal(false)
  protected readonly tipo = signal('')
  protected readonly motivo = signal('')
  protected readonly reviso = signal(false)
  protected readonly enviando = signal(false)
  protected readonly listo = signal(false)
  protected readonly error = signal<string | null>(null)
  protected readonly corto = computed(() => this.motivo().trim().length < MOTIVO_MINIMO)
  protected readonly hayCambios = computed(() => !this.listo() && (this.tipo() !== '' || this.motivo().trim() !== ''))
  protected readonly impedimento = computed(() => {
    const i = this.pedido().impedimento
    return i ? (IMPEDIMENTOS[i] ?? mensajeDe(undefined, 422)) : null
  })
  private readonly sesion = inject(Sesion)
  /** Los dos permisos que acepta el servidor. Ocultarlo no protege nada: el servidor lo exige igual. */
  protected readonly puede = computed(() => this.sesion.puede('REVERSO_SOLICITAR') || this.sesion.puede('REVERSO_AUTORIZAR'))
  private readonly devoluciones = devolucionesDe()
  private readonly inyector = inject(Injector)
  private readonly resultado = viewChild<ElementRef<HTMLElement>>('resultado')

  protected abrir(): void {
    this.reviso.set(false)
    this.error.set(null)
    this.abierto.set(true)
  }

  protected async pedir(): Promise<void> {
    if (this.enviando()) return
    this.reviso.set(true)
    if (!this.tipo() || this.corto()) return
    this.enviando.set(true)
    this.error.set(null)
    try {
      await this.devoluciones.pedirReverso(this.pedido().transaccionOriginalId, this.tipo(), this.motivo().trim())
      this.abierto.set(false)
      this.listo.set(true)
      this.hecho.emit()
      // El botón que abrió el diálogo ya no está: el foco pasa a lo que se acaba de decir.
      afterNextRender(() => this.resultado()?.nativeElement.focus(), { injector: this.inyector })
    } catch (e) {
      this.error.set(errorLeido(e).mensaje)
    } finally {
      this.enviando.set(false)
    }
  }
}
