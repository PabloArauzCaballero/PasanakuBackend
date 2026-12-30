import { computed, inject, Injectable, signal } from '@angular/core'
import { switchMap } from 'rxjs'
import type { RetiroDeSocio } from 'clientes/angular/nucleo-financiero'
import { crearApiDelSocio } from '../../../nucleo/api-del-socio'
import { sinConfirmar, type ErrorTraducido } from '../../../nucleo/errores'
import type { Plano } from '../../../nucleo/plano'
import { desenlace } from '../../../nucleo/rechazos'
import { SocioActivo } from '../../../nucleo/socio-activo'
import { CodigoDelRetiro } from './codigo-del-retiro'
import { ANTES_DE_LA_CLAVE, CAMBIO_LA_CUENTA, CAMPO_POR_CODIGO, DESAFIO_GASTADO, loQueSeConfirma, PIDE_CODIGO_NUEVO, retiroIgual, SIN_CUENTA, validarMonto, YA_REGISTRADO, type Billetera, type RetiroIgual } from './retiro'
import { RetirosEnDuda } from './retiros-en-duda'

type Campo = 'monto' | 'codigo'
type Retiro = Plano<RetiroDeSocio>

/**
 * El estado del retiro con segundo factor (CU-149 + step-up de identidad), fuera de la plantilla para que la vista
 * solo pinte. Orden: desafío de RETIRO → verificación del código → retiro con la evidencia. Una sola operación
 * viaja a la vez (`enviando`). Si no sabemos si el retiro llegó (sin red, plazo, 5xx, «en proceso» o un código que no
 * conocemos), queda EN DUDA: el monto no se cambia y el reintento reusa la MISMA `Idempotency-Key`, aunque la persona haya
 * salido, recargado o vuelto a ingresar o haya que pedirle otro código. El servidor devuelve la misma orden y no retiene dos veces (91.1.4).
 * El código confirma ESTE retiro (`CodigoDelRetiro`): si cambia la cuenta de destino, se pide otro.
 */
@Injectable()
export class FlujoDeRetiro {
  private readonly api = crearApiDelSocio()
  private readonly segundoFactor = new CodigoDelRetiro()
  private readonly dudas = inject(RetirosEnDuda)
  private readonly socio = inject(SocioActivo)
  /** El negocio de este retiro: el que estaba elegido al empezar, aunque después se cambie. */
  private socioId = ''
  private pidiendoRetiro = false
  /** Si ya había una duda antes de este envío. */
  private habiaDuda = false

  readonly paso = signal<1 | 2 | 3>(1)
  readonly montoEscrito = signal('')
  readonly montoContrato = signal<string | null>(null)
  readonly codigo = signal('')
  readonly enviando = signal(false)
  readonly retiro = signal<Retiro | null>(null)
  /** El monto de un retiro anterior de este negocio que no sabemos si se hizo. */
  readonly enDuda = computed(() => this.dudas.monto(this.socio.elegidoId() ?? ''))
  /** Un retiro igual y reciente que el servidor ya tiene (AP-CU11-25): se pregunta, nunca se decide solo. */
  readonly igual = signal<RetiroIgual | null>(null)
  /** Sube cuando el servidor no aceptó la confirmación: lo que se ve de la billetera pudo cambiar y hay que leerlo de nuevo. */
  readonly releer = signal(0)
  private readonly error = signal<{ campo?: Campo; mensaje: string } | null>(null)

  errorDe(campo: Campo): string | undefined {
    const e = this.error()
    return e?.campo === campo ? e.mensaje : undefined
  }

  errorGeneral(): string | undefined {
    const e = this.error()
    return e && !e.campo ? e.mensaje : undefined
  }

  limpiar(): void {
    this.error.set(null)
  }

  retirarTodo(disponible: string): void {
    this.montoEscrito.set(disponible)
    this.limpiar()
  }

  /** Paso 1 → 2: valida el monto contra el disponible (sin float) y abre el desafío de ESTE retiro. */
  continuar(b: Billetera): void {
    if (this.enviando()) return
    const enDuda = this.enDuda() // ese monto ya se validó, y si el retiro se hizo el disponible ya bajó
    const r = enDuda ? { contrato: enDuda } : validarMonto(this.montoEscrito(), b.disponible.monto)
    if ('error' in r) return this.error.set({ campo: 'monto', mensaje: r.error })
    this.montoContrato.set(r.contrato)
    this.socioId = this.socio.elegidoId() ?? ''
    this.pidiendoRetiro = false
    this.segundoFactor.soltar()
    const ligadura = this.ligadura(b)
    if (!ligadura) return this.error.set({ mensaje: SIN_CUENTA })
    this.enviando.set(true)
    this.segundoFactor.abrir(ligadura).subscribe({
      next: () => {
        this.enviando.set(false)
        this.paso.set(2)
      },
      error: (e: ErrorTraducido) => this.fallar(e),
    })
  }

  /** Paso 2 → 3: código → evidencia → retiro. Si la evidencia anterior quedó sin confirmar, se reusa. */
  confirmar(b: Billetera, esOtro = false): void {
    if (this.enviando()) return
    const ligadura = this.ligadura(b)
    if (!ligadura) return this.error.set({ mensaje: SIN_CUENTA })
    if (this.segundoFactor.confirmaOtraCosa(ligadura)) {
      this.segundoFactor.soltar()
      this.codigo.set('')
      this.igual.set(null)
      return this.error.set({ mensaje: CAMBIO_LA_CUENTA })
    }
    if (!this.segundoFactor.verificado() && !/^\d{6}$/.test(this.codigo())) return this.error.set({ campo: 'codigo', mensaje: 'Escribí los 6 dígitos que muestra tu aplicación.' })
    this.enviando.set(true)
    this.error.set(null)
    this.igual.set(null)
    this.pidiendoRetiro = false
    const retiro$ = this.segundoFactor.evidenciaDe(ligadura, this.codigo()).pipe(
      switchMap((ev) => {
        this.pidiendoRetiro = true
        this.habiaDuda = this.dudas.monto(this.socioId) !== null
        const otro = esOtro || this.dudas.esOtro(this.socioId) // el reintento repite el mismo cuerpo
        this.dudas.anotar(this.socioId, this.montoContrato()!, otro) // antes de enviar: si se recarga la página, no se pierde
        return this.api.retirar({ monto: this.montoContrato()!, moneda: 'BOB' }, ev, this.dudas.clave(this.socioId), otro)
      }),
    )
    retiro$.subscribe({
      next: (r) => {
        this.dudas.resolver(this.socioId)
        this.segundoFactor.soltar()
        this.enviando.set(false)
        this.retiro.set(r)
        this.paso.set(3)
      },
      error: (e: ErrorTraducido) => this.fallar(e),
    })
  }

  /** Era el mismo retiro: este no se hizo y no se pide. */
  esElMismo(): void {
    this.dudas.resolver(this.socioId)
    this.segundoFactor.soltar()
    this.reiniciar()
  }

  volver(): void {
    if (this.enviando()) return
    this.igual.set(null)
    this.codigo.set('')
    this.error.set(null)
    this.paso.set(1)
  }

  reiniciar(): void {
    this.igual.set(null)
    this.montoEscrito.set('')
    this.montoContrato.set(null)
    this.codigo.set('')
    this.retiro.set(null)
    this.error.set(null)
    this.paso.set(1)
  }

  private ligadura(b: Billetera) {
    return loQueSeConfirma(b, this.montoContrato()!, this.dudas.clave(this.socioId))
  }

  private fallar(e: ErrorTraducido): void {
    this.enviando.set(false)
    const pedido = this.pidiendoRetiro
    this.pidiendoRetiro = false
    if (!pedido) this.segundoFactor.fallo(e) // falló el código o su desafío: del retiro no dice nada
    const fin = !pedido || (this.habiaDuda && e.codigo && (ANTES_DE_LA_CLAVE.has(e.codigo) || e.codigo.startsWith('AP-VAL-'))) ? 'noDiceNada' : desenlace(e)
    if (fin === 'enDuda') {
      // No sabemos si llegó: se conserva todo (clave, evidencia, monto) y reintentar es seguro.
      this.error.set({ mensaje: e.codigo === 'AP-CU00-01' ? YA_REGISTRADO : `${e.mensaje} Podés volver a intentarlo: no se retira dos veces.` })
      return
    }
    if (sinConfirmar(e)) return this.error.set({ mensaje: e.mensaje })
    if (fin === 'rechazada') this.dudas.resolver(this.socioId)
    else if (pedido && !this.habiaDuda) this.dudas.olvidar(this.socioId)
    if (e.codigo === 'AP-CU11-25') return this.igual.set(retiroIgual(e.detalle)) // no se gastó el código: si es otro, sirve
    const pideCodigo = !!e.codigo && PIDE_CODIGO_NUEVO.has(e.codigo)
    if (fin === 'rechazada' || pideCodigo || (e.codigo && DESAFIO_GASTADO.has(e.codigo))) this.segundoFactor.soltar()
    if (pideCodigo) this.releer.update((n) => n + 1)
    const campo = e.codigo ? CAMPO_POR_CODIGO[e.codigo] : undefined
    if (campo === 'codigo' || pideCodigo) this.codigo.set('')
    if (campo === 'monto') this.paso.set(1)
    this.error.set({ campo, mensaje: e.mensaje })
  }
}
