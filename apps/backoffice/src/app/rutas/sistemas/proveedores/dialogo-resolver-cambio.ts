import { ChangeDetectionStrategy, Component, computed, input, output, signal, type OnInit } from '@angular/core'
import type { CambioDeProveedor } from 'clientes/angular/notificaciones/model/cambioDeProveedor'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { CampoDeFirma } from '../compartido/campo-de-firma'
import { traducirErrorDeGobierno } from '../dominio/errores-de-gobierno'
import { FirmaAtada } from '../dominio/firma-atada'
import { accionesDeCambio } from './dominio/cambios-de-proveedor'
import { consecuenciaDe, resumenDeCambio, type ProveedorConOperacion } from './dominio/operacion-de-proveedor'

const MINIMO = 3

/**
 * E6 · La segunda persona resuelve un cambio. Aprobar lo aplica en el momento y pide su segundo factor, atado a ESTE cambio;
 * rechazar no toca nada, así que pide solo el motivo.
 */
@Component({
  selector: 'ap-dialogo-resolver-cambio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, CampoDeFirma, Dialogo, ErrorDeEnvio],
  template: `
    <ap-dialogo [titulo]="aprueba() ? 'Aprobar el cambio' : 'Rechazar el cambio'" [textoDeConfirmar]="enviando() ? 'Confirmando…' : aprueba() ? 'Aprobar y aplicar' : 'Rechazar'" [destructivo]="!aprueba()" [cargando]="enviando()" [confirmarDeshabilitado]="!puede() || enviando()" [puedeDescartar]="puedeCerrar" [abierto]="true" (confirmar)="enviar()" (cancelar)="cerrar.emit()">
      <p class="que">{{ resumen() }}</p>
      <p class="porque">Motivo de quien lo pidió: {{ cambio().motivo }}</p>
      @if (aprueba()) {
        <ap-alerta tono="aviso" titulo="Qué va a pasar">{{ consecuencia() }} El cambio se aplica ahora y queda registrado con tu usuario como segunda persona.</ap-alerta>
        <ap-campo-de-firma class="firma" [firma]="firma" [deshabilitado]="enviando()" (pedir)="firma.pedir(atadura())" />
      } @else {
        <ap-area-de-texto etiqueta="Por qué no" [(valor)]="motivo" [maximo]="300" [deshabilitado]="enviando()" ayuda="Lo va a leer quien lo pidió. El proveedor queda como está." />
      }
      <ap-error-de-envio [error]="error()" />
    </ap-dialogo>
  `,
  styles: `.que { margin: 0; font: var(--t-cuerpo-fuerte); } .porque { margin: var(--s1) 0 var(--s4); color: var(--text-2); overflow-wrap: anywhere; } .firma { margin-top: var(--s4); }`,
})
export class DialogoResolverCambio implements OnInit {
  readonly cambio = input.required<CambioDeProveedor>()
  readonly aprueba = input.required<boolean>()
  /** Todos los proveedores: para decir si un canal se queda sin nadie, igual que a quien lo pidió. */
  readonly todos = input<readonly ProveedorConOperacion[]>([])
  readonly cerrar = output<void>()
  readonly resuelto = output<CambioDeProveedor>()
  private readonly cambios = accionesDeCambio()
  protected readonly firma = new FirmaAtada()
  protected readonly motivo = signal('')
  protected readonly enviando = signal(false)
  protected readonly error = signal<{ mensaje: string } | null>(null)
  protected readonly puedeCerrar = () => !this.enviando()
  protected readonly resumen = computed(() => resumenDeCambio(this.cambio()))
  protected readonly consecuencia = computed(() => {
    const p = this.todos().find((o) => o.id === this.cambio().proveedorId)
    // Sin saber cómo trabaja, no se afirma quién más lleva el canal.
    return p?.operacion ? consecuenciaDe(this.cambio().accion, p, this.todos()) : 'No pudimos ver cómo están trabajando los proveedores: no sabemos si otro lleva los mismos mensajes.'
  })
  protected readonly atadura = computed(() => ({ acto: 'CAMBIAR_PROVEEDOR_DE_MENSAJERIA', recurso: this.cambio().id }) as const)
  protected readonly puede = computed(() => (this.aprueba() ? this.firma.conEvidencia() || /^\d{6}$/.test(this.firma.codigo()) : this.motivo().trim().length >= MINIMO))

  /** Como en `ap-dialogo-de-acto`: el código se pide al abrir, así el campo ya dice de dónde sale. Rechazar no pide ninguno. */
  ngOnInit(): void {
    if (this.aprueba()) this.firma.pedir(this.atadura())
  }

  protected enviar(): void {
    if (this.enviando() || !this.puede()) return
    this.enviando.set(true)
    this.error.set(null)
    const id = this.cambio().id
    const pedido$ = this.aprueba() ? this.firma.firmar(this.atadura(), (e) => this.cambios.aprobar(id, e)) : this.cambios.rechazar(id, this.motivo().trim())
    pedido$.subscribe({
      next: (c) => {
        this.enviando.set(false)
        this.firma.confirmada()
        this.resuelto.emit(c)
      },
      error: (e: unknown) => {
        this.enviando.set(false)
        this.error.set(this.aprueba() ? this.fallo(e) : traducirErrorDeGobierno(e, 'No se pudo rechazar. Probá de nuevo; lo que escribiste sigue acá.'))
      },
    })
  }

  private fallo(e: unknown): { mensaje: string } | null {
    const r = this.firma.fallo(
      e,
      (t) => {
        const g = traducirErrorDeGobierno(t, 'No se pudo aprobar. Probá de nuevo en un momento.')
        return g.campo === 'codigo' ? { mensaje: g.mensaje, campo: 'codigo' } : { mensaje: g.mensaje }
      },
      'Este cambio no se puede confirmar. Actualizá la pantalla.',
    )
    if (r.tipo === 'sinConfirmar') return { mensaje: 'No sabemos si se aplicó: el servidor no contestó. Volvé a confirmar; si ya se había aplicado, no se repite.' }
    return r.aviso ? { mensaje: r.aviso } : null
  }
}
