import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { accionesDeCredenciales } from './dominio/credenciales'
import { errorDe, errorGeneral, traducirRechazo, type Rechazo } from './dominio/rechazos'
import { textosSocios } from './textos'

const t = textosSocios.credenciales
const CORREO = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

/**
 * CU-145 · «Enviar credenciales» al PRIMER ADMIN del socio aprobado. El rol va fijo en ADMIN (los demás los invita el
 * ADMIN desde el portal). Doble clic → un solo pedido (el botón se bloquea y la clave sale del contenido: repetir lo
 * mismo no manda otro correo). 409 AP-CU145-02 se explica (falta la versión inicial); AP-CU145-07 va al correo.
 */
@Component({
  selector: 'ap-seccion-de-credenciales',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo, ErrorDeEnvio],
  template: `
    <h2 class="titulo">{{ t.titulo }}</h2>
    <p class="nota">{{ t.proposito }}</p>
    @if (!aprobado()) {
      <ap-alerta tono="info">{{ t.soloAprobado }}</ap-alerta>
    } @else {
      @if (enviadoA()) { <ap-alerta tono="ok">{{ t.enviadas(enviadoA()!) }}</ap-alerta> }
      <div class="formulario">
        <ap-campo [etiqueta]="t.nombre" autocompletar="off" [(valor)]="nombre" [error]="errNombre()" />
        <ap-campo [etiqueta]="t.correo" tipo="email" autocompletar="off" [(valor)]="correo" [error]="errCorreo()" />
        <ap-error-de-envio [error]="general()" />
        <ap-boton variante="primario" icono="enviar" [cargando]="enviando()" [deshabilitado]="enviando()" (pulsado)="enviar()">{{ t.enviar }}</ap-boton>
      </div>
    }
  `,
  styles: `
    :host { display: grid; gap: var(--s3); }
    .titulo { font: var(--t-titulo-3); margin: 0; }
    .nota { color: var(--text-2); margin: 0; }
    .formulario { display: grid; gap: var(--s3); max-width: 36rem; }
  `,
})
export class SeccionDeCredenciales {
  readonly socioId = input.required<string>()
  readonly aprobado = input(false)

  private readonly acciones = accionesDeCredenciales()
  protected readonly t = t
  protected readonly nombre = signal('')
  protected readonly correo = signal('')
  protected readonly intento = signal(false)
  protected readonly enviando = signal(false)
  protected readonly enviadoA = signal<string | null>(null)
  protected readonly rechazo = signal<Rechazo | null>(null)
  protected readonly general = () => errorGeneral(this.rechazo())
  protected readonly errNombre = computed(() => (this.intento() && this.nombre().trim().length < 2 ? textosSocios.cuenta.obligatorio : undefined))
  protected readonly errCorreo = computed(() =>
    this.intento() && !CORREO.test(this.correo().trim()) ? t.correoInvalido : errorDe(this.rechazo(), 'correo'),
  )

  async enviar(): Promise<void> {
    if (this.enviando()) return
    this.intento.set(true)
    if (this.errNombre() || (this.intento() && !CORREO.test(this.correo().trim()))) return
    this.enviando.set(true)
    this.rechazo.set(null)
    try {
      const usuario = await this.acciones.enviar(this.socioId(), { correo: this.correo().trim(), nombre: this.nombre().trim(), rol: 'ADMIN' })
      this.enviadoA.set(usuario.correoEnmascarado ?? this.correo().trim())
    } catch (e) {
      this.rechazo.set(traducirRechazo(e))
    } finally {
      this.enviando.set(false)
    }
  }
}
