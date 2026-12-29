import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, effect, inject, untracked } from '@angular/core'
import { Router, RouterLink } from '@angular/router'
import type { BilleteraDeSocio } from 'clientes/angular/nucleo-financiero'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { BarraDePasos } from '@aportaya/ui/barra-de-pasos/barra-de-pasos'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { CampoMonto } from '@aportaya/ui/campo-monto/campo-monto'
import { CampoOTP } from '@aportaya/ui/campo-otp/campo-otp'
import { CuentaEnmascarada } from '@aportaya/ui/cuenta-enmascarada/cuenta-enmascarada'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { enfocarPrimerCampoAlCambiar } from '@aportaya/ui/foco/foco'
import { Monto } from '@aportaya/ui/monto/monto'
import { TarjetaKPI } from '@aportaya/ui/tarjeta-kpi/tarjeta-kpi'
import type { Plano } from '../../nucleo/plano'
import { ErrorDeLectura } from '../comun/error-de-lectura'
import { ESTADO_DE_RETIRO, rotuloDe } from '../comun/estados'
import { cuentaEnEspera } from '../comun/espera-de-la-cuenta'
import { SocioActivo } from '../../nucleo/socio-activo'
import { crearUrlDelSocio } from '../../nucleo/url-del-socio'
import { ComprobanteDeRetiro } from './comprobante-de-retiro'
import { FlujoDeRetiro } from './dominio/flujo-de-retiro'

type Billetera = Plano<BilleteraDeSocio>

/**
 * CU-149 · retirar el saldo disponible a la cuenta verificada del negocio, solo ADMIN y solo con los retiros
 * habilitados (la guarda lo oculta; el servidor lo vuelve a exigir). Tres pasos: monto → código de la aplicación de
 * autenticación (step-up de identidad) → comprobante. El botón queda bloqueado de punta a punta mientras viaja; un
 * reintento sin respuesta reusa la misma `Idempotency-Key` y la misma evidencia: no se retira dos veces.
 */
@Component({
  selector: 'ap-vista-de-retiro',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, BarraDePasos, Boton, CabeceraDePagina, CampoMonto, CampoOTP, ComprobanteDeRetiro, CuentaEnmascarada, EstadoDePantalla, Fecha, Monto, RouterLink, TarjetaKPI, ErrorDeLectura],
  providers: [FlujoDeRetiro],
  template: `
    <ap-cabecera-de-pagina eyebrow="Dinero" titulo="Retirar" descripcion="Pasá tu saldo disponible a la cuenta del negocio. Te pedimos el código de tu aplicación de autenticación para confirmarlo." />
    @if (!puede()) {
      <ap-alerta tono="info">Los retiros todavía no están habilitados para tu negocio, o tu rol no puede retirar. Si creés que es un error, escribinos.</ap-alerta>
    } @else {
      <ap-estado-de-pantalla [recurso]="billetera" etiquetaDeCarga="Cargando tu saldo" mensajeVacio="Todavía no hay billetera para este negocio." (reintentar)="billetera.reload()">
        <ng-template #plantillaError let-e><ap-error-de-lectura [error]="e" (reintentar)="billetera.reload()" /></ng-template>
        @if (billetera.hasValue()) {
          @let b = billetera.value();
          <div class="resumen">
            <ap-tarjeta-kpi etiqueta="Disponible para retirar" [valor]="b.disponible.monto" [moneda]="b.disponible.moneda" icono="billetera" tono="ok" />
            <section class="destino" aria-labelledby="titulo-destino">
              <h2 id="titulo-destino">Va a la cuenta</h2>
              @if (b.cuentaBancaria; as c) { <ap-cuenta-enmascarada [numero]="c.enmascarado" [banco]="c.entidadFinanciera" /> }
              @else { <p class="sub">Sin cuenta registrada.</p> }
            </section>
          </div>
          @if (bloqueo(); as motivo) {
            <ap-alerta tono="aviso">{{ motivo }}</ap-alerta>
          } @else if (f.paso() !== 3) {
            <ap-barra-de-pasos [pasos]="pasos" [actual]="f.paso()" />
            @switch (f.paso()) {
              @case (1) {
                <form class="tarjeta" novalidate aria-labelledby="titulo-monto" (submit)="$event.preventDefault(); f.continuar(b)">
                  <h2 id="titulo-monto">{{ f.enDuda() ? 'Confirmá tu retiro anterior' : '¿Cuánto querés retirar?' }}</h2>
                  @if (f.enDuda(); as monto) {
                    <ap-alerta tono="aviso">Todavía no sabemos si tu retiro anterior se hizo. Confirmalo de nuevo con tu código: si ya se hizo, no se retira otra vez.</ap-alerta>
                    <p class="importe">Retiro sin confirmar: <ap-monto [monto]="monto" [moneda]="b.disponible.moneda" /></p>
                  } @else {
                    <ap-campo-monto etiqueta="Monto a retirar" [(valor)]="f.montoEscrito" [error]="f.errorDe('monto')" (valorChange)="f.limpiar()" />
                    <ap-boton variante="enlace" (pulsado)="f.retirarTodo(b.disponible.monto)">Retirar todo el disponible</ap-boton>
                  }
                  @if (f.errorGeneral(); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
                  <div class="acciones"><ap-boton tipo="submit" variante="primario" icono="flechaDerecha" [cargando]="f.enviando()">{{ f.enviando() ? 'Preparando…' : 'Continuar' }}</ap-boton></div>
                </form>
              }
              @case (2) {
                @if (f.igual(); as otro) {
                  <section class="tarjeta" aria-labelledby="titulo-igual">
                    <h2 id="titulo-igual" tabindex="-1">¿Es otro retiro?</h2>
                    <ap-alerta tono="aviso">Hace poco se pidió un retiro igual desde tu negocio. Este todavía no se hizo.</ap-alerta>
                    <p class="importe"><ap-monto [monto]="f.montoContrato()!" [moneda]="b.disponible.moneda" /> @if (otro.pedidoEn) { · pedido el <ap-fecha [iso]="otro.pedidoEn" /> } @if (otro.estado) { · {{ rotulo(otro.estado) }} }</p>
                    <div class="acciones">
                      <ap-boton variante="primario" (pulsado)="esElMismo()">Es el mismo</ap-boton>
                      <ap-boton variante="fantasma" (pulsado)="f.confirmar(b, true)">Es otro retiro</ap-boton>
                    </div>
                  </section>
                } @else {
                <form class="tarjeta" novalidate aria-labelledby="titulo-codigo" (submit)="$event.preventDefault(); f.confirmar(b)">
                  <h2 id="titulo-codigo" tabindex="-1">Confirmá con tu código</h2>
                  <p class="importe">Vas a retirar <ap-monto [monto]="f.montoContrato()!" [moneda]="b.disponible.moneda" /></p>
                  <ap-campo-otp etiqueta="Código de 6 dígitos de tu aplicación" [(valor)]="f.codigo" [error]="f.errorDe('codigo')" (valorChange)="f.limpiar()" (completado)="f.confirmar(b)" />
                  @if (f.errorGeneral(); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
                  <div class="acciones">
                    <ap-boton tipo="submit" variante="primario" icono="retiro" [cargando]="f.enviando()">{{ f.enviando() ? 'Retirando…' : 'Confirmar retiro' }}</ap-boton>
                    @if (!f.enDuda()) { <ap-boton variante="fantasma" [deshabilitado]="f.enviando()" (pulsado)="f.volver()">Cambiar el monto</ap-boton> }
                  </div>
                </form>
                }
              }
            }
          }
        }
      </ap-estado-de-pantalla>
      @if (f.paso() === 3) {
        <ap-barra-de-pasos [pasos]="pasos" [actual]="3" />
        <ap-comprobante-de-retiro [retiro]="f.retiro()!" (otro)="f.reiniciar(); billetera.reload()" />
      }
    }
    <a class="volver" routerLink="/billetera">Ver la billetera y los retiros</a>
  `,
  styles: `
    :host { display: grid; gap: var(--s4); }
    .resumen { --columna-minima-resumen: 16rem; display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, var(--columna-minima-resumen)), 1fr)); gap: var(--s4); margin-bottom: var(--s4); }
    .destino { display: grid; gap: var(--s2); align-content: start; padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    .tarjeta { display: grid; gap: var(--s4); max-width: calc(var(--s7) * 9); padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    h2 { margin: 0; font: var(--t-titulo-3); color: var(--text); }
    .destino h2 { font: var(--t-etiqueta); color: var(--text-3); }
    .sub { margin: 0; color: var(--text-3); }
    .importe { margin: 0; font: var(--t-cuerpo); color: var(--text-2); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s3); }
    .volver { justify-self: start; color: var(--brand-texto); font: var(--t-cuerpo-fuerte); }
    .volver:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class VistaDeRetiro {
  private readonly url = crearUrlDelSocio('billeteras-de-socio')
  private readonly socio = inject(SocioActivo)
  protected readonly f = inject(FlujoDeRetiro)
  private readonly router = inject(Router)
  /** WCAG 2.4.3: al preguntar «¿Es otro retiro?», y al contestar, el foco no se pierde. */
  protected readonly foco = enfocarPrimerCampoAlCambiar(this.f.igual, '#titulo-igual, #titulo-codigo')
  protected readonly rotulo = (estado: string) => rotuloDe(ESTADO_DE_RETIRO, estado).texto
  protected readonly pasos = ['Monto', 'Código', 'Listo']
  protected readonly puede = computed(() => this.socio.puede('retirar'))
  readonly billetera = httpResource<Billetera>(() => (this.puede() ? this.url('') : undefined))

  /** Con el retiro pedido, el saldo de antes ya no es cierto. El comprobante va aparte: si la lectura falla, no se pierde. */
  private readonly alDiaTrasRetirar = effect(() => {
    if (this.f.paso() === 3) untracked(() => this.billetera.reload())
  })

  /** Si el código no valió, la cuenta de destino pudo cambiar: se muestra la de ahora antes de pedir otro. */
  private readonly alDiaSiNoValio = effect(() => {
    if (this.f.releer()) untracked(() => this.billetera.reload())
  })

  protected esElMismo(): void {
    this.f.esElMismo()
    void this.router.navigateByUrl('/billetera')
  }

  /** Lo que impide retirar hoy, dicho antes de que la persona lo intente (el servidor lo vuelve a validar). */
  protected readonly bloqueo = computed(() => {
    if (!this.billetera.hasValue() || this.f.paso() === 3) return null
    const b = this.billetera.value()
    const c = b.cuentaBancaria
    if (!b.retirosHabilitados) return 'Los retiros todavía no están habilitados para tu negocio.'
    if (!c) return 'Todavía no hay una cuenta bancaria para recibir retiros. Pedile a Operaciones que la registre.'
    if (c.estadoVerificacion !== 'VERIFICADO') return 'Operaciones está verificando la cuenta del negocio. Vas a poder retirar cuando termine.'
    if (cuentaEnEspera(c)) return 'La cuenta del negocio cambió hace poco: por seguridad, los retiros se habilitan cuando termine ese período.'
    if (!this.f.enDuda() && !/[1-9]/.test(b.disponible.monto)) return 'No tenés saldo disponible para retirar. Cuando se liberen tus ventas, lo vas a ver acá.'
    return null
  })
}
