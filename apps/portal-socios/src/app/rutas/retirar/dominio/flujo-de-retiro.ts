import { Injectable, signal } from '@angular/core'
import { map, of, switchMap, type Observable } from 'rxjs'
import type { RetiroDeSocio } from 'clientes/angular/nucleo-financiero'
import { crearApiDelSocio } from '../../../nucleo/api-del-socio'
import { ClaveDeOperacion } from '../../../nucleo/clave-de-operacion'
import { sinConfirmar, type ErrorTraducido } from '../../../nucleo/errores'
import type { Plano } from '../../../nucleo/plano'
import { CAMPO_POR_CODIGO, PIDE_CODIGO_NUEVO, validarMonto } from './retiro'

type Campo = 'monto' | 'codigo'
type Retiro = Plano<RetiroDeSocio>

/**
 * El estado del retiro con segundo factor (CU-149 + step-up de identidad), fuera de la plantilla para que la vista
 * solo pinte. Orden: desafío de RETIRO → verificación del código → retiro con la evidencia. Una sola operación
 * viaja a la vez (`enviando`). Si no sabemos si el retiro llegó (sin red, plazo, 5xx), el reintento reusa la MISMA
 * `Idempotency-Key` y la MISMA evidencia: el servidor devuelve la misma orden y no retiene dos veces (91.1.4).
 * El desafío va con el contrato v1 de identidad (solo `proposito`): la atadura a monto/recurso (v2) es solo para
 * firmas de operador (`ADMIN`) y con `RETIRO` responde 422 AP-CU04-12 (`identidad.yaml`, `EntradaDesafioDeStepUp`).
 */
@Injectable()
export class FlujoDeRetiro {
  private readonly api = crearApiDelSocio()
  private readonly claveDesafio = new ClaveDeOperacion()
  private readonly claveRetiro = new ClaveDeOperacion()
  private desafioId: string | null = null
  private evidencia: string | null = null

  readonly paso = signal<1 | 2 | 3>(1)
  readonly montoEscrito = signal('')
  readonly montoContrato = signal<string | null>(null)
  readonly codigo = signal('')
  readonly enviando = signal(false)
  readonly retiro = signal<Retiro | null>(null)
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

  /** Paso 1 → 2: valida el monto contra el disponible (sin float) y abre el desafío de RETIRO (contrato v1). */
  continuar(disponible: string): void {
    if (this.enviando()) return
    const r = validarMonto(this.montoEscrito(), disponible)
    if ('error' in r) return this.error.set({ campo: 'monto', mensaje: r.error })
    this.montoContrato.set(r.contrato)
    this.desafioId = null
    this.evidencia = null
    this.enviando.set(true)
    this.abrirDesafio().subscribe({
      next: () => {
        this.enviando.set(false)
        this.paso.set(2)
      },
      error: (e: ErrorTraducido) => this.fallar(e),
    })
  }

  /** Paso 2 → 3: código → evidencia → retiro. Si la evidencia anterior quedó sin confirmar, se reusa. */
  confirmar(): void {
    if (this.enviando()) return
    if (!this.evidencia && !/^\d{6}$/.test(this.codigo())) return this.error.set({ campo: 'codigo', mensaje: 'Escribí los 6 dígitos que muestra tu aplicación.' })
    this.enviando.set(true)
    this.error.set(null)
    const evidencia$: Observable<string> = this.evidencia
      ? of(this.evidencia)
      : (this.desafioId ? of(this.desafioId) : this.abrirDesafio()).pipe(
          switchMap((id) => this.api.verificarDesafio(id, this.codigo())),
          map((v) => (this.evidencia = v.evidencia)),
        )
    evidencia$.pipe(switchMap((ev) => this.api.retirar({ monto: this.montoContrato()!, moneda: 'BOB' }, ev, this.claveRetiro.valor()))).subscribe({
      next: (r) => {
        this.claveRetiro.cerrar()
        this.evidencia = null
        this.desafioId = null
        this.enviando.set(false)
        this.retiro.set(r)
        this.paso.set(3)
      },
      error: (e: ErrorTraducido) => this.fallar(e),
    })
  }

  volver(): void {
    if (this.enviando()) return
    this.codigo.set('')
    this.error.set(null)
    this.paso.set(1)
  }

  reiniciar(): void {
    this.montoEscrito.set('')
    this.montoContrato.set(null)
    this.codigo.set('')
    this.retiro.set(null)
    this.error.set(null)
    this.paso.set(1)
  }

  private abrirDesafio(): Observable<string> {
    return this.api.abrirDesafio({ proposito: 'RETIRO' }, this.claveDesafio.valor()).pipe(
      map((d) => {
        this.claveDesafio.cerrar()
        return (this.desafioId = d.desafioId)
      }),
    )
  }

  private fallar(e: ErrorTraducido): void {
    this.enviando.set(false)
    if (sinConfirmar(e)) {
      // No sabemos si llegó: se conserva todo (clave, evidencia, monto) y reintentar es seguro.
      this.error.set({ mensaje: `${e.mensaje} Podés volver a intentarlo: no se retira dos veces.` })
      return
    }
    this.claveRetiro.cerrar(e)
    this.claveDesafio.cerrar(e)
    this.evidencia = null
    if (e.codigo && PIDE_CODIGO_NUEVO.has(e.codigo)) this.desafioId = null
    const campo = e.codigo ? CAMPO_POR_CODIGO[e.codigo] : undefined
    if (campo === 'codigo') this.codigo.set('')
    if (campo === 'monto') {
      this.desafioId = null
      this.paso.set(1)
    }
    this.error.set({ campo, mensaje: e.mensaje })
  }
}
