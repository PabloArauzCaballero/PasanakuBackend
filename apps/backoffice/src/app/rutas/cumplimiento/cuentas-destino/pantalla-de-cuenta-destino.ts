import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { GrupoRadio, type OpcionDeRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { SeccionClaveValor, type ClaveValor } from '@aportaya/ui/seccion-clave-valor/seccion-clave-valor'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { senalDeRed } from '../../../nucleo/senal-de-red'
import { Sesion } from '../../../nucleo/sesion'
import { CampoDeFirma } from '../../sistemas/compartido/campo-de-firma'
import { FirmaAtada } from '../../sistemas/dominio/firma-atada'
import type { CuentaPorVerificar } from './dominio/cuentas-por-verificar'
import { ataduraDeCuenta, crearVerificarCuenta, MOTIVO_MAXIMO_CUENTA, problemasDeEntrada, rechazoDeCuenta, rechazoParaFirma, type DecisionDeCuenta, type SalidaVerificacionOperador } from './dominio/verificacion-de-cuenta'
import { textosCuentaDestino, textosCuentasPorVerificar } from './textos'

type Envio = 'inactivo' | 'enviando' | 'confirmado' | 'sinConfirmar' | 'rechazado'

/**
 * La cuenta llega elegida desde la lista: esta pantalla no pide ningún identificador.
 *
 * P-25 · un operador con `VERIFICACION_RESOLVER` decide si la cuenta destino es del titular, con step-up v2 atado a la
 * cuenta (`VERIFICAR_CUENTA_DESTINO`, sin monto). Contra DOBLE de entregas 2.10.0 (EJEC-10) hasta integrarlo.
 */
@Component({
  selector: 'ap-pantalla-de-cuenta-destino',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, CabeceraDePagina, CampoDeFirma, DialogoDeConfirmacion, GrupoRadio, SeccionClaveValor],
  template: `
    <section class="pantalla" aria-labelledby="titulo-cuenta-destino">
      <ap-cabecera-de-pagina id="titulo-cuenta-destino" eyebrow="Cumplimiento" [titulo]="t.titulo" [descripcion]="t.bajada" />
      <ap-seccion-clave-valor [titulo]="c.cuenta" [items]="datos()" />
      <div class="tarjeta">
        @if (resultado(); as r) {
          <ap-alerta [tono]="r.estado === 'VERIFICADA' ? 'ok' : 'info'" role="status">
            {{ r.estado === 'VERIFICADA' ? t.hecho.VERIFICADA(desde(r)) : t.hecho.RECHAZADA }}
            @if (!r.esNueva) { {{ t.hecho.yaRegistrada }} }
          </ap-alerta>
          <div class="acciones"><ap-boton variante="secundario" icono="flechaIzquierda" (pulsado)="volver.emit()">{{ t.otra }}</ap-boton></div>
        } @else {
          @if (!puedeDecidir()) { <ap-alerta tono="info">{{ e.sinSesionDeOperador }}</ap-alerta> }
          @if (sinRed()) { <ap-alerta tono="aviso">{{ t.sinConexion }}</ap-alerta> }
          @if (envio() === 'sinConfirmar') { <ap-alerta tono="aviso">{{ e.sinConfirmar }}</ap-alerta> }
          @if (aviso(); as mensaje) { <ap-alerta tono="error">{{ mensaje }}</ap-alerta> }
          <form (submit)="$event.preventDefault(); revisar()" novalidate>
            <fieldset class="bloque" [disabled]="bloqueado() || firma.conEvidencia()">
              <ap-grupo-radio [etiqueta]="c.decision" [opciones]="opciones" [(elegido)]="decision" />
            </fieldset>
            @if (errores().decision; as m) { <p class="error-campo" role="alert">{{ m }}</p> }
            <ap-area-de-texto [etiqueta]="c.motivo" [ayuda]="c.motivoAyuda" [maximo]="maximo" [error]="errores().motivo" [deshabilitado]="bloqueado() || firma.conEvidencia()" [(valor)]="motivo" />
            <ap-campo-de-firma [firma]="firma" [ayuda]="t.codigoAyuda" [deshabilitado]="bloqueado()" (pedir)="pedirCodigo()" />
            <div class="acciones">
              <ap-boton variante="primario" tipo="submit" icono="enviar" [cargando]="bloqueado()" [deshabilitado]="bloqueado()">
                {{ bloqueado() ? t.enviando : envio() === 'sinConfirmar' ? t.reintentar : textoDeConfirmar() }}
              </ap-boton>
              <ap-boton variante="fantasma" [deshabilitado]="bloqueado()" (pulsado)="volver.emit()">{{ t.volver }}</ap-boton>
            </div>
          </form>
        }
      </div>
      <ap-dialogo-de-confirmacion [titulo]="decision() === 'RECHAZADA' ? t.pregunta.RECHAZADA : t.pregunta.VERIFICADA" [descripcion]="descripcionDeConfirmacion()" [textoDeConfirmar]="textoDeConfirmar()" [textoDeCancelar]="t.confirmacion.cancelar" [destructivo]="decision() === 'RECHAZADA'" [cargando]="bloqueado()" [abierto]="confirmando()" (abiertoChange)="$event || confirmando.set(false)" (confirmar)="enviar()" />
    </section>
  `,
  styleUrl: './pantalla-de-cuenta-destino.css',
})
export class PantallaDeCuentaDestino {
  readonly cuenta = input.required<CuentaPorVerificar>()
  readonly volver = output<void>()
  protected readonly t = textosCuentaDestino
  protected readonly c = textosCuentaDestino.campos
  protected readonly e = textosCuentaDestino.errores
  protected readonly maximo = MOTIVO_MAXIMO_CUENTA
  private readonly sesion = inject(Sesion)
  private readonly verificar = crearVerificarCuenta()
  protected readonly opciones: OpcionDeRadio[] = [
    { valor: 'VERIFICADA', texto: this.c.verificada },
    { valor: 'RECHAZADA', texto: this.c.rechazada },
  ]
  protected readonly decision = signal<string | null>(null)
  protected readonly motivo = signal('')
  protected readonly firma = new FirmaAtada()
  protected readonly envio = signal<Envio>('inactivo')
  protected readonly confirmando = signal(false)
  protected readonly aviso = signal('')
  protected readonly errores = signal<{ decision?: string; motivo?: string }>({})
  protected readonly resultado = signal<SalidaVerificacionOperador | null>(null)
  protected readonly sinRed = senalDeRed()
  protected readonly puedeDecidir = computed(() => this.sesion.puede('VERIFICACION_RESOLVER'))
  protected readonly bloqueado = computed(() => this.envio() === 'enviando')
  protected readonly textoDeConfirmar = computed(() => (this.decision() === 'RECHAZADA' ? this.t.confirmar.RECHAZADA : this.t.confirmar.VERIFICADA))
  protected readonly descripcionDeConfirmacion = computed(() => (this.decision() === 'RECHAZADA' ? this.t.confirmacion.RECHAZADA : this.t.confirmacion.VERIFICADA))

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.bajada)
  }

  protected readonly datos = computed<ClaveValor[]>(() => {
    const { titularNombre, entidadFinanciera, tipoCuenta, moneda, numeroEnmascarado, estado } = this.cuenta()
    const { columnas, tipos, estados } = textosCuentasPorVerificar
    return [
      { etiqueta: columnas.titularNombre, valor: titularNombre },
      { etiqueta: columnas.entidadFinanciera, valor: `${entidadFinanciera} · ${tipos[tipoCuenta]} · ${moneda}` },
      { etiqueta: columnas.numeroEnmascarado, valor: numeroEnmascarado },
      { etiqueta: columnas.estado, valor: estados[estado] },
    ]
  })

  protected desde(r: SalidaVerificacionOperador): string | null {
    return r.disponibleDesde ? new Date(r.disponibleDesde).toLocaleString('es-BO', { dateStyle: 'medium', timeStyle: 'short' }) : null
  }

  /** Submit: valida en el cliente (lo que el contrato rechazaría) y pide confirmación antes de firmar. */
  protected revisar(): void {
    if (this.bloqueado() || !this.validar()) return
    this.confirmando.set(true)
  }

  protected enviar(): void {
    if (this.bloqueado() || !this.validar()) return
    const cuenta = this.cuenta().cuentaId
    const decision = this.decision() as DecisionDeCuenta
    const motivo = this.motivo().trim()
    this.envio.set('enviando')
    this.aviso.set('')
    this.firma.firmar(ataduraDeCuenta(cuenta), (evidenciaMfa) => this.verificar(cuenta, { decision, motivo, evidenciaMfa })).subscribe({
      next: (r) => {
        this.firma.confirmada()
        this.resultado.set(r)
        this.envio.set('confirmado')
        this.confirmando.set(false)
      },
      error: (x: unknown) => this.alFallar(x),
    })
  }

  /** El código se pide para ESTA cuenta. */
  protected pedirCodigo(): void {
    this.firma.pedir(ataduraDeCuenta(this.cuenta().cuentaId))
  }

  private validar(): boolean {
    const problemas = problemasDeEntrada(this.cuenta().cuentaId, (this.decision() ?? '') as DecisionDeCuenta | '', this.motivo())
    this.errores.set(Object.fromEntries(problemas.map((c) => [c, this.e[c as 'decision' | 'motivo']])))
    const codigoOk = this.firma.validar(this.e.codigoFalta)
    return problemas.length === 0 && codigoOk
  }

  /** Sin respuesta NO es «no pasó»: todo lo escrito y la evidencia se conservan. Un rechazo va a su campo (regla 95.3). */
  private alFallar(x: unknown): void {
    this.confirmando.set(false)
    const d = this.firma.fallo(x, rechazoParaFirma, this.e.ataduraLocal)
    this.envio.set(d.tipo)
    if (d.tipo !== 'rechazado' || !d.aviso) return
    const r = rechazoDeCuenta(x as Parameters<typeof rechazoDeCuenta>[0])
    if (r.campo === 'decision' || r.campo === 'motivo') this.errores.set({ [r.campo]: r.mensaje })
    // Lo que es de la cuenta (ya no existe, ya se decidió) no tiene campo: va arriba.
    else this.aviso.set(r.campo === 'cuentaId' ? r.mensaje : d.aviso)
  }
}
