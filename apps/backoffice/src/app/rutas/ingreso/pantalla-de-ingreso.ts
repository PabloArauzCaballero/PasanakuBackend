import { ChangeDetectionStrategy, Component, Injector, afterNextRender, computed, inject, signal } from '@angular/core'
import { ActivatedRoute, Router, RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { CampoContrasena } from '@aportaya/ui/campo-contrasena/campo-contrasena'
import { enfocarPrimerCampoAlCambiar } from '@aportaya/ui/foco/foco'
import { Icono } from '@aportaya/ui/icono/icono'
import { EntradaAutenticacionPlataformaEnum } from 'clientes/angular/identidad'
import type { ErrorTraducido } from '../../nucleo/errores'
import { Sesion } from '../../nucleo/sesion'
import { crearAutenticar, huellaDeEstaPestana } from './dominio/cu04-autenticar'
import { leerIdentificador } from './dominio/identificador'
import { AVISOS, codigosParaEnviar, erroresDelPaso, modoSegunCodigo, TEXTOS_DEL_PASO, type ModoDeSegundoPaso } from './dominio/pasos-de-ingreso'
import { PrimerAutenticador } from './autenticador/primer-autenticador'
import { PanelDeMarca } from './panel-de-marca'
import { SegundoPaso } from './segundo-paso'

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
  imports: [Alerta, Boton, Campo, CampoContrasena, Icono, PanelDeMarca, PrimerAutenticador, RouterLink, SegundoPaso],
  template: `
    <main>
      <ap-panel-de-marca />

      <section class="lado" aria-labelledby="titulo-ingreso">
        <div class="tarjeta">
          <div class="cabecera">
            <img class="simbolo" src="marca/isotipo-aporteo.png" alt="" width="48" height="48" decoding="async" />
            <p class="ceja">{{ paso() === 'credencial' ? 'Acceso de operadores' : textos().ceja }}</p>
            <h1 id="titulo-ingreso" tabindex="-1">{{ permiso() ? 'Activá tu autenticador' : paso() === 'credencial' ? 'Bienvenido de vuelta' : 'Confirmá que sos vos' }}</h1>
            <p class="bajada">{{ permiso() ? 'Es un paso único. Tenés unos minutos para completarlo.' : paso() === 'credencial' ? 'Ingresá con tu correo o tu teléfono para entrar al backoffice.' : conRespaldo() && modo() === 'totp' ? 'Ingresá uno de los códigos de respaldo que guardaste.' : textos().bajada }}</p>
          </div>

          @if (permiso(); as p) {
            <ap-primer-autenticador [permiso]="p" (terminado)="alActivar($event)" />
          } @else {
          @if (error(); as e) {
            <ap-alerta tono="error">{{ e }}</ap-alerta>
          } @else if (aviso(); as a) {
            <ap-alerta [tono]="a.tono">{{ a.texto }}</ap-alerta>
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
              <ap-segundo-paso [modo]="modo()" [conRespaldo]="conRespaldo()" [enviando]="enviando()" [(codigo)]="codigo" [(codigoCorreo)]="codigoCorreo" [errorCodigo]="errorCodigo()" [errorCorreo]="errorCorreo()" (completado)="enviar()" (alternar)="alternarRespaldo()" (reenviar)="reenviar()" />
            }

            <ap-boton variante="primario" tipo="submit" [icono]="paso() === 'credencial' ? 'flechaDerecha' : 'candado'" [ancho]="true" [cargando]="enviando()" [deshabilitado]="enviando()">
              {{ paso() === 'credencial' || modo() === 'enrolar' ? 'Continuar' : 'Entrar' }}
            </ap-boton>

            @if (paso() === 'codigo') {
              <ap-boton variante="enlace" icono="flechaIzquierda" [ancho]="true" (pulsado)="volver()">Usar otra cuenta</ap-boton>
            }
          </form>
          @if (paso() === 'credencial' || conRespaldo()) { <a class="recuperar" routerLink="/acceso/recuperar">No puedo entrar</a> }
          }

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
  private readonly huella = huellaDeEstaPestana(); private readonly injector = inject(Injector)

  protected readonly paso = signal<Paso>('credencial')
  protected readonly foco = enfocarPrimerCampoAlCambiar(this.paso) // WCAG 2.4.3: el foco no se pierde al cambiar de paso
  protected readonly identificador = signal(''); protected readonly credencial = signal(''); protected readonly codigo = signal('')
  protected readonly modo = signal<ModoDeSegundoPaso>('totp'); protected readonly conRespaldo = signal(false)
  protected readonly textos = computed(() => TEXTOS_DEL_PASO[this.modo()])
  /** CU-194: el permiso de enrolamiento. Solo en memoria; no es una sesión. */
  protected readonly permiso = signal<string | null>(null); protected readonly activado = signal(false)
  protected readonly codigoCorreo = signal(''); protected readonly errorCorreo = signal<string | undefined>(undefined)
  protected readonly enviando = signal(false)
  protected readonly error = signal<string | null>(null)
  /** ADR-038 §1 y R-SEG-11: quien cerró la sesión vuelve acá con su motivo, y se dice; no es un silencio. */
  private readonly motivo = this.route.snapshot.queryParamMap.get('motivo') ?? ''
  protected readonly aviso = computed(() => (this.paso() !== 'credencial' ? undefined : this.activado() ? AVISOS['activado'] : AVISOS[this.motivo]))
  protected readonly errorIdentificador = signal<string | undefined>(undefined)
  // Cada error de forma va con su campo (95.3.1); el del servidor, que no dice qué dato falló, va en la alerta.
  protected readonly errorCredencial = signal<string | undefined>(undefined); protected readonly errorCodigo = signal<string | undefined>(undefined)

  protected enviar(): void {
    if (this.enviando()) return
    this.error.set(null)

    const lectura = leerIdentificador(this.identificador())
    this.errorIdentificador.set(lectura.ok ? undefined : lectura.error)
    this.errorCredencial.set(this.credencial().length < 8 ? 'La contraseña tiene al menos 8 caracteres.' : undefined)
    const escritos = this.paso() === 'codigo' ? { modo: this.modo(), conRespaldo: this.conRespaldo(), codigo: this.codigo(), codigoCorreo: this.codigoCorreo() } : null
    const errores = escritos ? erroresDelPaso(escritos) : {}
    this.errorCodigo.set(errores.codigo); this.errorCorreo.set(errores.correo)
    if (!lectura.ok || this.errorCredencial() || this.errorCodigo() || this.errorCorreo()) return

    this.enviando.set(true)
    this.autenticar({
      ...lectura.valor,
      credencial: this.credencial(),
      huellaDispositivo: this.huella,
      plataforma: EntradaAutenticacionPlataformaEnum.Web,
      ...(escritos ? codigosParaEnviar(escritos) : {}),
    }).subscribe({
      next: (salida) => {
        this.enviando.set(false)
        if (salida.enrolamiento) return this.abrirEnrolamiento(salida.enrolamiento.token)
        if (salida.requiereFactorAdicional || !salida.tokenAcceso) return this.pedirCodigo()
        this.sesion.abrirConToken(salida.tokenAcceso)
        this.credencial.set(''); this.codigoCorreo.set(''); this.codigo.set('')
        void this.router.navigateByUrl(this.destinoTrasIngreso())
      },
      error: (e: ErrorTraducido) => {
        this.enviando.set(false)
        const modo = modoSegunCodigo(e.codigo)
        if (modo) {
          this.modo.set(modo)
          return this.pedirCodigo()
        }
        if (this.paso() === 'codigo') this.codigo.set('')
        // Un 401 sin código en el ingreso no es «tu sesión venció»: es la credencial (sin decir cuál dato falló).
        this.error.set(e.estado === 401 && !e.codigo ? MENSAJE_CREDENCIAL : e.mensaje)
      },
    })
  }

  protected volver(): void {
    this.paso.set('credencial')
    this.modo.set('totp'); this.conRespaldo.set(false); this.codigoCorreo.set(''); this.errorCorreo.set(undefined)
    this.credencial.set('')
    this.codigo.set('')
    this.error.set(null)
    this.errorCodigo.set(undefined)
  }

  protected reenviar(): void {
    this.codigoCorreo.set(''); this.codigo.set(''); this.errorCorreo.set(undefined)
    this.paso.set('credencial'); this.enviar()
  }

  protected alternarRespaldo(): void {
    this.conRespaldo.update((v) => !v); this.codigo.set(''); this.errorCodigo.set(undefined); this.error.set(null)
  }

  /** CU-194: la clave ya no hace falta; el permiso vive acá hasta que se usa. */
  private abrirEnrolamiento(token: string): void {
    this.credencial.set(''); this.codigo.set(''); this.permiso.set(token)
    afterNextRender(() => document.getElementById('titulo-ingreso')?.focus(), { injector: this.injector })
  }

  protected alActivar(activo: boolean): void {
    this.permiso.set(null); this.volver(); this.activado.set(activo)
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
