import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core'
import { ActivatedRoute, Router, RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { CampoContrasena } from '@aportaya/ui/campo-contrasena/campo-contrasena'
import { CampoOTP } from '@aportaya/ui/campo-otp/campo-otp'
import { enfocarPrimerCampoAlCambiar } from '@aportaya/ui/foco/foco'
import { Icono } from '@aportaya/ui/icono/icono'
import { EntradaAutenticacionPlataformaEnum, FactorPresentadoTipoEnum } from 'clientes/angular/identidad'
import type { ErrorTraducido } from '../../nucleo/errores'
import { Sesion } from '../../nucleo/sesion'
import { crearAutenticar, huellaDeEstaPestana } from './dominio/cu04-autenticar'
import { leerIdentificador } from './dominio/identificador'
import { PanelDeMarca } from './panel-de-marca'

type Paso = 'credencial' | 'codigo'
const MENSAJE_CREDENCIAL = 'El correo, el teléfono o la contraseña no coinciden.'

/**
 * CU-04 · El ingreso de un operador al backoffice, con la anatomía del portal interno
 * de Atlas: panel de marca a la izquierda y tarjeta a la derecha.
 *
 * Dos pasos, porque así responde `identidad`: con la credencial correcta contesta
 * `AP-CU04-03` («falta el factor»), y R-SEG-10 exige segundo factor a todo operador
 * sin excepción. El código se manda en un segundo `POST /sesiones` junto con la
 * credencial, que **vive solo en esta pantalla** y se borra al abrir la sesión.
 *
 * Se entra con el correo **o** el teléfono (un solo campo). Nunca se distingue «esa
 * cuenta no existe» de «la contraseña no coincide»: el servidor no lo dice y esta
 * pantalla tampoco lo adivina.
 */
@Component({
  selector: 'ap-pantalla-de-ingreso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo, CampoContrasena, CampoOTP, Icono, PanelDeMarca, RouterLink],
  template: `
    <main>
      <ap-panel-de-marca />

      <section class="lado" aria-labelledby="titulo-ingreso">
        <div class="tarjeta">
          <div class="cabecera">
            <img class="simbolo" src="marca/isotipo-aporteo.png" alt="" width="48" height="48" decoding="async" />
            <p class="ceja">{{ paso() === 'credencial' ? 'Acceso de operadores' : (tripleFactor() ? 'Verificación de superadministrador' : 'Segundo factor') }}</p>
            <h1 id="titulo-ingreso">{{ paso() === 'credencial' ? 'Bienvenido de vuelta' : 'Confirmá que sos vos' }}</h1>
            <p class="bajada">
              {{ paso() === 'credencial' ? 'Ingresá con tu correo o tu teléfono para entrar al backoffice.' : (porCorreo() ? 'Ingresá el código que te enviamos al correo.' : tripleFactor() ? 'Ingresá el código del correo y el de tu aplicación de autenticación.' : 'Ingresá el código de 6 dígitos de tu aplicación de autenticación.') }}
            </p>
          </div>

          @if (error(); as e) {
            <ap-alerta tono="error">{{ e }}</ap-alerta>
          } @else if (cerradaPorClave && paso() === 'credencial') {
            <ap-alerta tono="info">Tu sesión se cerró porque cambiaste tu clave; entrá con tu clave nueva.</ap-alerta>
          } @else if (cerradaPorInactividad && paso() === 'credencial') {
            <ap-alerta tono="info">Cerramos tu sesión porque pasaron 15 minutos sin actividad. Ingresá de nuevo y volvés a la pantalla en la que estabas.</ap-alerta>
          }

          <form (submit)="$event.preventDefault(); enviar()" novalidate>
            @if (paso() === 'credencial') {
              <ap-campo
                etiqueta="Correo o teléfono"
                tipo="text"
                marcador="nombre@aportaya.bo o 71234567"
                autocompletar="username"
                ayuda="El correo o el teléfono con el que te dieron de alta."
                [(valor)]="identificador"
                [error]="errorIdentificador()"
              />
              <ap-campo-contrasena [(valor)]="credencial" [error]="errorCredencial()" />
            } @else {
              @if (tripleFactor()) {
                <p>Código del correo</p>
                <ap-campo-otp etiqueta="Código del correo" [(valor)]="codigoCorreo" [error]="errorCorreo()" />
                <p>Código del autenticador</p>
              }
              <ap-campo-otp [etiqueta]="porCorreo() ? 'Código del correo' : 'Código del autenticador'" [(valor)]="codigo" [error]="errorCodigo()" (completado)="enviar()" />
              @if (tripleFactor() || porCorreo()) {
                <ap-boton variante="enlace" [deshabilitado]="enviando()" (pulsado)="reenviar()">Enviar otro código por correo</ap-boton>
              }
            }

            <ap-boton variante="primario" tipo="submit" [icono]="paso() === 'credencial' ? 'flechaDerecha' : 'candado'" [ancho]="true" [cargando]="enviando()" [deshabilitado]="enviando()">
              {{ paso() === 'credencial' ? 'Continuar' : 'Entrar' }}
            </ap-boton>

            @if (paso() === 'codigo') {
              <ap-boton variante="enlace" icono="flechaIzquierda" [ancho]="true" (pulsado)="volver()">Usar otra cuenta</ap-boton>
            }
          </form>
          @if (paso() === 'credencial') { <a class="recuperar" routerLink="/acceso/recuperar">No puedo entrar</a> }

          <p class="nota">
            <ap-icono nombre="candado" tamano="s4" />
            La sesión se renueva con una cookie segura y el token nunca se guarda en el navegador. Todas las acciones quedan auditadas.
          </p>
        </div>
        <p class="aviso">Acceso únicamente para personal autorizado de AportaYa.</p>
      </section>
    </main>
  `,
  styleUrl: './pantalla-de-ingreso.css',
})
export class PantallaDeIngreso {
  private readonly autenticar = crearAutenticar()
  private readonly sesion = inject(Sesion); private readonly router = inject(Router); private readonly route = inject(ActivatedRoute)
  private readonly huella = huellaDeEstaPestana()

  protected readonly paso = signal<Paso>('credencial')
  protected readonly foco = enfocarPrimerCampoAlCambiar(this.paso) // WCAG 2.4.3: el foco no se pierde al cambiar de paso
  protected readonly identificador = signal(''); protected readonly credencial = signal(''); protected readonly codigo = signal('')
  protected readonly tripleFactor = signal(false); protected readonly porCorreo = signal(false)
  protected readonly codigoCorreo = signal(''); protected readonly errorCorreo = signal<string | undefined>(undefined)
  protected readonly enviando = signal(false)
  protected readonly error = signal<string | null>(null)
  /** ADR-038 §1: el shell cerró la sesión por inactividad y lo dice acá, no con un silencio. */
  protected readonly cerradaPorInactividad = this.route.snapshot.queryParamMap.get('motivo') === 'inactividad'
  /** GU-C: cambiar la clave cierra todas las sesiones (R-SEG-11); la pantalla de cambio vuelve acá con este motivo. */
  protected readonly cerradaPorClave = this.route.snapshot.queryParamMap.get('motivo') === 'clave'
  protected readonly errorIdentificador = signal<string | undefined>(undefined)
  // Cada error de forma va con su campo (95.3.1); el del servidor, que no dice qué dato falló, va en la alerta.
  protected readonly errorCredencial = signal<string | undefined>(undefined); protected readonly errorCodigo = signal<string | undefined>(undefined)

  protected enviar(): void {
    if (this.enviando()) return
    this.error.set(null)

    const lectura = leerIdentificador(this.identificador())
    this.errorIdentificador.set(lectura.ok ? undefined : lectura.error)
    this.errorCredencial.set(this.credencial().length < 8 ? 'La contraseña tiene al menos 8 caracteres.' : undefined)
    this.errorCodigo.set(this.paso() === 'codigo' && this.codigo().length !== 6 ? 'El código tiene 6 dígitos: completalo para entrar.' : undefined)
    this.errorCorreo.set(this.tripleFactor() && this.paso() === 'codigo' && !/^\d{6}$/.test(this.codigoCorreo()) ? 'Completá los 6 dígitos del correo.' : undefined)
    if (!lectura.ok || this.errorCredencial() || this.errorCodigo() || this.errorCorreo()) return

    this.enviando.set(true)
    this.autenticar({
      ...lectura.valor,
      credencial: this.credencial(),
      huellaDispositivo: this.huella,
      plataforma: EntradaAutenticacionPlataformaEnum.Web,
      ...(this.tripleFactor() && this.paso() === 'codigo' ? { codigoCorreo: this.codigoCorreo() } : {}),
      ...(this.paso() === 'codigo' ? { factor: { tipo: FactorPresentadoTipoEnum.Totp, valor: this.codigo() } } : {}),
    }).subscribe({
      next: (salida) => {
        this.enviando.set(false)
        if (salida.requiereFactorAdicional || !salida.tokenAcceso) {
          this.pedirCodigo()
          return
        }
        this.sesion.abrirConToken(salida.tokenAcceso)
        this.credencial.set('')
        this.codigoCorreo.set('')
        this.codigo.set('')
        void this.router.navigateByUrl(this.destinoTrasIngreso())
      },
      error: (e: ErrorTraducido) => {
        this.enviando.set(false)
        if (e.codigo === 'AP-CU04-03' || e.codigo === 'AP-CU04-10' || e.codigo === 'AP-CU04-13') {
          this.tripleFactor.set(e.codigo === 'AP-CU04-13')
          this.porCorreo.set(e.codigo === 'AP-CU04-10')
          this.pedirCodigo()
          return
        }
        if (this.paso() === 'codigo') this.codigo.set('')
        // Un 401 sin código en el ingreso no es «tu sesión venció»: es la credencial (sin decir cuál dato falló).
        this.error.set(e.estado === 401 && !e.codigo ? MENSAJE_CREDENCIAL : e.mensaje)
      },
    })
  }

  protected volver(): void {
    this.paso.set('credencial')
    this.tripleFactor.set(false); this.porCorreo.set(false); this.codigoCorreo.set(''); this.errorCorreo.set(undefined)
    this.credencial.set('')
    this.codigo.set('')
    this.error.set(null)
    this.errorCodigo.set(undefined)
  }

  protected reenviar(): void {
    this.codigoCorreo.set(''); this.codigo.set(''); this.errorCorreo.set(undefined)
    this.paso.set('credencial'); this.enviar()
  }

  private pedirCodigo(): void {
    this.codigo.set(''); this.paso.set('codigo')
  }

  /** `volverA` solo si es una ruta interna real (regla `frontend-security`: nunca una URL externa). */
  private destinoTrasIngreso(): string {
    const volverA = this.route.snapshot.queryParamMap.get('volverA')
    return volverA && volverA.startsWith('/') && !volverA.startsWith('//') ? volverA : '/tablero'
  }
}
