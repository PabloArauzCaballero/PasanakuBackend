import { ChangeDetectionStrategy, Component, computed, effect, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { ListaDeOpciones, type Opcion } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import type { ErrorDeGobierno } from '../dominio/errores-de-gobierno'
import { accionesDeCuentasDeServicio, candidatasACuentaDeServicio } from '../dominio/gobierno-de-roles'
import { DialogoDeActo } from '../compartido/dialogo-de-acto'
import { campoDelRegistro, errorDelCampo } from './errores-de-registro'

const EFECTO = 'La cuenta queda bajo gobierno con su nombre y vencimiento: desde acá se rota su clave o se revoca.'

/**
 * Registering a service account (GU-18, CU-136). The account is picked from the users that already carry a live
 * SERVICIO_* role and are not registered yet (`GET /cuentas-servicio/candidatas`): nobody pastes a UUID. The candidate
 * list resolves its own loading, empty, error and data states inside the step-up dialog, which stays untouched.
 */
@Component({
  selector: 'ap-registro-de-cuenta-de-servicio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo, DialogoDeActo, ListaDeOpciones],
  template: `
    <ap-dialogo-de-acto [camposPropios]="['rol', 'ambito', 'vigencia']" [atadura]="{ acto: 'REGISTRAR_CUENTA_DE_SERVICIO' }" titulo="Registrar cuenta de servicio" textoDeConfirmar="Registrar" [valido]="valido()" [maximoDeMotivo]="160" [efecto]="efecto" [accion]="registrar" [(error)]="error" [abierto]="true" (abiertoChange)="!$event && cerrado.emit()" (completado)="registrada.emit()">
      <div class="campos">
        @if (candidatas.isLoading() && !candidatas.hasValue()) {
          <ap-lista-de-opciones etiqueta="Cuenta a registrar" [opciones]="[]" textoVacio="Cargando cuentas aprovisionadas…" [deshabilitado]="true" ayuda="Buscando los usuarios con un rol SERVICIO_* que todavía no están registrados." />
        } @else if (candidatas.error()) {
          <ap-alerta tono="error" titulo="No pudimos traer las cuentas aprovisionadas">
            <p class="sub">Revisá tu conexión y volvé a intentar. Lo que ya escribiste se conserva.</p>
            <ap-boton variante="secundario" tamano="sm" (pulsado)="candidatas.reload()">Volver a intentar</ap-boton>
          </ap-alerta>
        } @else if (opciones().length === 0) {
          <ap-alerta tono="info" titulo="No hay cuentas para registrar">
            <p class="sub">Acá aparecen los usuarios que portan un rol SERVICIO_* y todavía no tienen cuenta registrada. Aprovisioná primero la cuenta del servicio (en TEST, con el guion de cuentas de servicio) y actualizá esta lista.</p>
            <ap-boton variante="secundario" tamano="sm" icono="recarga" (pulsado)="candidatas.reload()">Actualizar lista</ap-boton>
          </ap-alerta>
        } @else {
          <ap-lista-de-opciones etiqueta="Cuenta a registrar" [opciones]="opciones()" textoVacio="Elegí una cuenta aprovisionada" [(valor)]="usuarioId" [error]="errorDe('cuenta')" ayuda="Usuarios con un rol SERVICIO_* vigente y sin cuenta registrada." />
        }
        <ap-campo etiqueta="Nombre" [(valor)]="nombre" [error]="errorDe('nombre')" ayuda="Para reconocerla: por ejemplo, «Servicio de entregas»." />
        <ap-campo etiqueta="Vence el" tipo="date" [(valor)]="vence" [error]="errorDe('vigencia')" ayuda="Dentro de la vigencia máxima configurada." />
      </div>
    </ap-dialogo-de-acto>
  `,
  styles: `
    .campos { display: grid; gap: var(--s3); }
    .sub { margin: var(--s2) 0; font: var(--t-cuerpo-chico); color: var(--text-2); }
  `,
})
export class RegistroDeCuentaDeServicio {
  readonly cerrado = output<void>()
  readonly registrada = output<void>()

  private readonly acciones = accionesDeCuentasDeServicio()
  protected readonly candidatas = candidatasACuentaDeServicio()
  protected readonly efecto = EFECTO
  protected readonly usuarioId = signal('')
  protected readonly nombre = signal('')
  protected readonly vence = signal('')
  protected readonly error = signal<ErrorDeGobierno | null>(null)

  protected readonly opciones = computed<Opcion[]>(() =>
    (this.candidatas.hasValue() ? this.candidatas.value() : []).map((c) => ({ valor: c.usuarioId, texto: `${c.codigoPublico} · ${c.rolCodigo}` })),
  )
  protected readonly valido = computed(
    () => this.opciones().some((o) => o.valor === this.usuarioId()) && this.nombre().trim().length > 0 && this.vence() !== '',
  )

  constructor() {
    // A rejected account (already registered, or no longer a service identity) means the list is stale: refresh it.
    effect(() => {
      if (campoDelRegistro(this.error()) === 'cuenta') this.candidatas.reload()
    })
  }

  protected errorDe(campo: 'cuenta' | 'nombre' | 'vigencia'): string | undefined {
    return errorDelCampo(this.error(), campo)
  }

  protected readonly registrar = (evidenciaMfa: string, motivo: string) =>
    this.acciones.registrar({ usuarioId: this.usuarioId(), nombre: this.nombre().trim(), venceEn: `${this.vence()}T23:59:59Z`, motivo, evidenciaMfa })
}
