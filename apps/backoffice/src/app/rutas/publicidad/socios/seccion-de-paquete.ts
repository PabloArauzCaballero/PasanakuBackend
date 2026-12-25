import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { accionesDePaquetes, recursoDePaqueteDelSocio, recursoDePaquetes, resumenDePaquete } from './dominio/paquetes'
import { traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { ExpedienteDeSocio, Paquete } from './dominio/tipos'
import { textosSocios } from './textos'

const t = textosSocios.paquete

/**
 * CU-175 · El paso «Paquete»: elegir muestra qué habilita ANTES de confirmar; ya habilitado, qué incluye y cuánto usa. Cambiarlo
 * pide un motivo y avisa que bajar un tope no borra lo que ya existe. Solo con el expediente aprobado (el servidor lo exige).
 */
@Component({
  selector: 'ap-seccion-de-paquete',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo, ErrorDeEnvio, Esqueleto, EstadoDeError, Fecha, GrupoRadio, RouterLink],
  template: `
    <h2 class="titulo">{{ t.titulo }}</h2>
    <p class="nota">{{ t.proposito }}</p>
    @if (!aprobado()) { <ap-alerta tono="info">{{ textos.pasos.sinAprobar }}</ap-alerta> }
    @else if (cargando()) { <ap-esqueleto forma="filas" [lineas]="3" etiqueta="Cargando los paquetes" /> }
    @else if (falla(); as e) { <ap-estado-de-error [mensaje]="e.mensaje" [trazaId]="e.trazaId" (reintentar)="reintentar()" /> }
    @else {
      @if (vigente(); as v) {
        <div class="vigente">
          <strong>{{ v.paquete.nombre }}</strong>
          <ul>@for (r of resumen(v.paquete); track r) { <li>{{ r }}</li> }</ul>
          <p class="nota">{{ t.vigente }} <ap-fecha [iso]="v.vigenteDesde" />. {{ t.uso(v.uso.productos, v.uso.usuarios) }}</p>
        </div>
      }
      @if (vigente() && !cambiando()) { <ap-boton icono="paquete" (pulsado)="cambiando.set(true)">{{ t.cambiar }}</ap-boton> }
      @else if (!opciones().length) { <p class="nota">{{ t.sinPaquetes }} <a routerLink="/publicidad/socios/paquetes">{{ textos.paquetes.titulo }}</a></p> }
      @else {
        <ap-grupo-radio variante="tarjetas" [etiqueta]="t.elegir" [opciones]="opciones()" [(elegido)]="elegido" />
        @if (vigente()) {
          <p class="nota">{{ t.bajarTope }}</p>
          <ap-campo class="motivo" [etiqueta]="t.motivo" [(valor)]="motivo" [error]="faltaMotivo() ? textos.decision.motivoObligatorio : undefined" />
        }
        <ap-error-de-envio [error]="rechazo()" />
        <div class="acciones">
          <ap-boton variante="primario" icono="aprobar" [cargando]="enviando()" [deshabilitado]="enviando() || !elegido()" (pulsado)="habilitar()">{{ t.habilitar }}</ap-boton>
          @if (vigente()) { <ap-boton variante="fantasma" [deshabilitado]="enviando()" (pulsado)="cerrar()">{{ t.cancelar }}</ap-boton> }
        </div>
      }
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; }
    .titulo { font: var(--t-titulo-3); margin: 0; }
    .nota { color: var(--text-2); margin: 0; font: var(--t-cuerpo-chico); }
    .vigente { display: grid; gap: var(--s2); padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); }
    ul { margin: 0; padding-inline-start: var(--s5); }
    .motivo { max-width: 36rem; }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s3); }
    ap-boton { justify-self: start; }
    a { color: var(--brand-texto); }
  `,
})
export class SeccionDePaquete {
  readonly expediente = input.required<ExpedienteDeSocio>()
  readonly cambio = output<void>()

  private readonly acciones = accionesDePaquetes()
  protected readonly t = t
  protected readonly textos = textosSocios
  protected readonly aprobado = computed(() => this.expediente().estado === 'APROBADO')
  private readonly socio = computed(() => (this.aprobado() && this.expediente().paquete ? this.expediente().socioId : undefined))
  private readonly lista = recursoDePaquetes()
  private readonly delSocio = recursoDePaqueteDelSocio(() => this.socio())
  protected readonly vigente = computed(() => (this.delSocio.hasValue() ? this.delSocio.value() : null))
  protected readonly cargando = computed(() => (this.lista.isLoading() && !this.lista.hasValue()) || (this.delSocio.isLoading() && !this.delSocio.hasValue()))
  protected readonly falla = computed(() => {
    const e = this.lista.error() ?? this.delSocio.error()
    return e ? traducirRechazo(e) : null
  })
  private readonly nombres = computed(() => new Map((this.lista.hasValue() ? this.lista.value().categoriasDisponibles : []).map((c) => [c.codigo, c.nombre])))
  protected readonly resumen = (p: Paquete) => resumenDePaquete(p, this.nombres())
  protected readonly opciones = computed(() =>
    (this.lista.hasValue() ? this.lista.value().items : [])
      .filter((p) => p.estado === 'ACTIVO' && p.paqueteId !== this.vigente()?.paquete.paqueteId)
      .map((p) => ({ valor: p.paqueteId, texto: p.nombre, detalle: this.resumen(p).join('. ') })),
  )
  protected readonly cambiando = signal(false)
  protected readonly elegido = signal<string | null>(null)
  protected readonly motivo = signal('')
  protected readonly faltaMotivo = signal(false)
  protected readonly enviando = signal(false)
  protected readonly rechazo = signal<Rechazo | null>(null)

  protected reintentar(): void {
    this.lista.reload()
    this.delSocio.reload()
  }
  protected cerrar(): void {
    this.cambiando.set(false)
    this.elegido.set(null)
    this.rechazo.set(null)
  }

  async habilitar(): Promise<void> {
    const paquete = this.elegido()
    if (this.enviando() || !paquete) return
    const cambia = !!this.vigente()
    this.faltaMotivo.set(cambia && this.motivo().trim().length < 5)
    if (this.faltaMotivo()) return
    this.enviando.set(true)
    this.rechazo.set(null)
    try {
      await this.acciones.habilitar(this.expediente().socioId, paquete, cambia ? this.motivo().trim() : null)
      this.motivo.set('')
      this.cerrar()
      this.delSocio.reload()
      this.cambio.emit()
    } catch (e) {
      const r = traducirRechazo(e)
      this.rechazo.set(r)
      if (r.codigo === 'AP-CU175-01') this.lista.reload()
    } finally {
      this.enviando.set(false)
    }
  }
}
