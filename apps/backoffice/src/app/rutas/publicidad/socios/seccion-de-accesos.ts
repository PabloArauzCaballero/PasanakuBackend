import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import type { Tono } from '@aportaya/ui/tono/tono'
import { accionesDeCredenciales, recursoDeAccesos } from './dominio/credenciales'
import { traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { EstadoDeAcceso, ExpedienteDeSocio, UsuarioDelSocio } from './dominio/tipos'
import { PersonasSinRol } from './personas-sin-rol'
import { SeccionDeCredenciales } from './seccion-de-credenciales'
import { textosSocios } from './textos'

const t = textosSocios.credenciales
const TONO: Record<EstadoDeAcceso, Tono> = { ACTIVO: 'ok', INVITACION_PENDIENTE: 'info', INVITACION_VENCIDA: 'aviso', SIN_ACCESO: 'neutro', SIN_DATO: 'neutro' }

/**
 * CU-145 · El último paso: quién entra al portal del negocio y en qué está su invitación, con reenvío y revocación. El operador
 * pone a la primera persona administradora; al resto lo administra el negocio. Quitar el acceso se confirma diciendo qué pasa.
 */
@Component({
  selector: 'ap-seccion-de-accesos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, ChipEstado, DialogoDeConfirmacion, ErrorDeEnvio, Esqueleto, EstadoDeError, Fecha, PersonasSinRol, SeccionDeCredenciales],
  template: `
    <h2 class="titulo">{{ t.titulo }}</h2>
    <p class="nota">{{ t.proposito }}</p>
    @if (!habilitado()) { <ap-alerta tono="info">{{ t.soloConPaquete }}</ap-alerta> }
    @else {
      @if (aviso()) { <div role="status"><ap-alerta tono="ok">{{ aviso() }}</ap-alerta></div> }
      @if (usuarios.isLoading() && !usuarios.hasValue()) { <ap-esqueleto forma="filas" [lineas]="2" etiqueta="Cargando los accesos" /> }
      @else if (usuarios.error()) { <ap-estado-de-error [mensaje]="falla().mensaje" [trazaId]="falla().trazaId" (reintentar)="usuarios.reload()" /> }
      @else if (activos().length === 0 && sinRol().length === 0) { <p class="nota">{{ t.vacio }}</p> }
      @else {
        @if (!hayAdministrador()) { <ap-alerta tono="aviso">{{ t.sinAdministrador }}</ap-alerta> }
        <ul>
          @for (u of activos(); track u.representanteId) {
            <li>
              <div class="quien"><strong>{{ u.nombre }}</strong><span class="nota">{{ textos.plantillas[u.plantilla ?? u.rol] }} · {{ u.correoEnmascarado }}</span></div>
              <div class="estado"><ap-chip-estado [tono]="tono[acceso(u)]">{{ textos.accesos[acceso(u)] }}</ap-chip-estado>@if (u.acceso?.invitacionVenceEn; as v) { <span class="nota">{{ acceso(u) === 'INVITACION_VENCIDA' ? 'venció' : 'vence' }} <ap-fecha [iso]="v" /></span> }</div>
              <div class="acciones">
                @if (pendiente(u)) { <ap-boton tamano="sm" icono="enviar" [cargando]="ocupado() === u.representanteId" [deshabilitado]="!!ocupado()" (pulsado)="reenviar(u)">{{ t.reenviar }}</ap-boton> }
                <ap-boton tamano="sm" variante="fantasma" icono="prohibido" [deshabilitado]="!!ocupado()" (pulsado)="aRevocar.set(u); confirmando.set(true)">{{ t.revocar }}</ap-boton>
              </div>
            </li>
          }
        </ul>
      }
      <ap-error-de-envio [error]="rechazo()" />
      <ap-personas-sin-rol [socioId]="expediente().socioId" [personas]="sinRol()" (intentado)="alAsignar($event)" />
      <ap-seccion-de-credenciales [socioId]="expediente().socioId" (enviada)="alInvitar()" />
      <ap-dialogo-de-confirmacion [titulo]="t.revocar" [descripcion]="t.confirmarRevocar(aRevocar()?.nombre ?? '')" [textoDeConfirmar]="t.revocar" [destructivo]="true" [cargando]="!!ocupado()" [(abierto)]="confirmando" (confirmar)="revocar()" (cancelar)="confirmando.set(false)" />
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .titulo { font: var(--t-titulo-3); margin: 0; }
    .nota { color: var(--text-2); margin: 0; font: var(--t-cuerpo-chico); overflow-wrap: anywhere; }
    ul:not(:has(li)) { display: none; }
    ul { list-style: none; margin: 0; padding: 0; }
    li { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: var(--s2) var(--s4); padding: var(--s3) 0; border-bottom: var(--borde-fino) solid var(--border); }
    .quien { display: grid; min-width: 0; flex: 1 1 14rem; }
    .estado, .acciones { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); }
  `,
})
export class SeccionDeAccesos {
  readonly expediente = input.required<ExpedienteDeSocio>()
  readonly cambio = output<void>()

  private readonly acciones = accionesDeCredenciales()
  protected readonly t = t
  protected readonly textos = textosSocios
  protected readonly tono = TONO
  /** Un negocio que ya operaba puede tener usuarios sin haber pasado por el paso de paquete. */
  protected readonly habilitado = computed(() => this.expediente().estado === 'APROBADO' && (!!this.expediente().paquete || (this.expediente().usuariosActivos ?? 0) > 0))
  protected readonly usuarios = recursoDeAccesos(() => (this.habilitado() ? this.expediente().socioId : undefined))
  protected readonly activos = computed(() => (this.usuarios.hasValue() ? this.usuarios.value().items.filter((u) => u.estado === 'ACTIVO') : []))
  protected readonly sinRol = computed(() => (this.usuarios.hasValue() ? (this.usuarios.value().sinRol ?? []) : []))
  protected readonly hayAdministrador = computed(() => this.activos().some((u) => u.rol === 'ADMIN'))
  protected readonly falla = computed(() => traducirRechazo(this.usuarios.error()))
  protected readonly acceso = (u: UsuarioDelSocio): EstadoDeAcceso => u.acceso?.estado ?? 'SIN_DATO'
  protected readonly pendiente = (u: UsuarioDelSocio) => ['INVITACION_PENDIENTE', 'INVITACION_VENCIDA'].includes(this.acceso(u))
  protected readonly ocupado = signal<string | null>(null)
  protected readonly aviso = signal<string | null>(null)
  protected readonly rechazo = signal<Rechazo | null>(null)
  protected readonly aRevocar = signal<UsuarioDelSocio | null>(null)
  protected readonly confirmando = signal(false)

  protected alInvitar(): void {
    this.aviso.set(null)
    this.usuarios.reload()
    this.cambio.emit()
  }

  protected alAsignar(listo: boolean): void {
    this.usuarios.reload()
    if (listo) this.cambio.emit()
  }

  protected reenviar(u: UsuarioDelSocio): Promise<void> {
    return this.hacer(u, t.reenviada, () => this.acciones.reenviar(this.expediente().socioId, u.representanteId))
  }

  protected async revocar(): Promise<void> {
    const u = this.aRevocar()
    if (!u) return
    await this.hacer(u, t.revocado, () => this.acciones.revocar(this.expediente().socioId, u.representanteId))
    this.confirmando.set(false)
    this.cambio.emit()
  }

  private async hacer(u: UsuarioDelSocio, listo: string, accion: () => Promise<unknown>): Promise<void> {
    if (this.ocupado()) return
    this.ocupado.set(u.representanteId)
    this.rechazo.set(null)
    this.aviso.set(null)
    try {
      await accion()
      this.aviso.set(listo)
    } catch (e) {
      this.rechazo.set(traducirRechazo(e))
    } finally {
      this.ocupado.set(null)
      this.usuarios.reload()
    }
  }
}
