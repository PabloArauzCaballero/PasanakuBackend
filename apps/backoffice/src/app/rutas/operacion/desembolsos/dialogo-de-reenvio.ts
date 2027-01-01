import { ChangeDetectionStrategy, Component, computed, inject, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Campo } from '@aportaya/ui/campo/campo'
import { CuentaEnmascarada } from '@aportaya/ui/cuenta-enmascarada/cuenta-enmascarada'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { Monto } from '@aportaya/ui/monto/monto'
import { firstValueFrom } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { CampoDeFirma } from '../../sistemas/compartido/campo-de-firma'
import { FirmaAtada } from '../../sistemas/dominio/firma-atada'
import type { AtaduraDeDinero } from '../../sistemas/dominio/paso-de-seguridad-v2'
import { fechaComoSeVe } from '../comun/como-se-ve'
import { REFERENCIA, reenvios, type EstadoDelReenvio } from './dominio/cu28-reenvio'
import { textosDesembolsos } from './textos'

type Escrito = { referencia: string; fecha: string }

/** CU-28 · pedir o aprobar el reenvío. Ante un fallo queda abierto con lo escrito (regla 95.3.3). */
@Component({
  selector: 'ap-dialogo-de-reenvio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Campo, CampoDeFirma, CuentaEnmascarada, Dialogo, Esqueleto, EstadoDeError, Monto],
  template: `
    <ap-dialogo [titulo]="t.titulo" [textoDeConfirmar]="accion()" [textoDeCancelar]="t.cerrar" [cargando]="enviando()" [confirmarDeshabilitado]="enviando() || cargando()" [(abierto)]="abierto" (confirmar)="confirmar()" (cancelar)="abierto.set(false)">
      <div class="cuerpo">
        @if (cargando()) { <ap-esqueleto forma="lineas" [lineas]="3" [etiqueta]="t.cargando" /> }
        @else if (fallaDeCarga(); as f) { <ap-estado-de-error [titulo]="t.noCargo" [mensaje]="f.mensaje" [trazaId]="f.trazaId" [conReintento]="f.estado !== 403" (reintentar)="cargar()" /> }
        @else if (estado(); as e) {
          <p>{{ t.monto }}: <ap-monto [monto]="e.monto.monto" [moneda]="e.monto.moneda" [etiqueta]="t.monto" /></p>
          <p class="id">{{ t.entrega }}: {{ e.entregaId }}</p>
          @if (e.cuentaDestino; as c) {
            <p>{{ t.cuenta }}: <ap-cuenta-enmascarada [numero]="c.numeroEnmascarado" [banco]="c.banco" /></p>
            @if (c.yaRechazoUnEnvio && e.impedimento !== 'CUENTA_RECHAZADA') { <ap-alerta tono="aviso">{{ t.mismaCuenta }}</ap-alerta> }
          } @else { <ap-alerta tono="aviso">{{ t.sinCuenta }}</ap-alerta> }
          @switch (modo()) {
            @case ('impedido') { <ap-alerta tono="aviso">{{ t.impedimentos[e.impedimento!] }}</ap-alerta> }
            @case ('espera') { <ap-alerta tono="info">{{ t.esperaOtra }}</ap-alerta> }
            @case ('mira') { <ap-alerta tono="info">{{ t.sinPermiso }}</ap-alerta> }
            @case ('aprobar') {
              <p>{{ t.explicaAprobar }}</p>
              @for (o of e.ordenesPorDocumentar; track o.ordenId) { <p>{{ t.orden(fecha(o.creadaEn)) }}: <strong>{{ o.referencia }}</strong> ({{ o.fecha }})</p> }
              <ap-campo-de-firma [firma]="firma" [deshabilitado]="enviando()" [ayuda]="t.firma" (pedir)="pedirCodigo()" />
            }
            @case ('pedir') {
              <p>{{ t.explicaPedir }}</p>
              @for (o of e.ordenesPorDocumentar; track o.ordenId) {
                <fieldset [disabled]="enviando()">
                  <legend>{{ t.orden(fecha(o.creadaEn)) }}</legend>
                  <ap-campo [etiqueta]="t.referencia" [ayuda]="t.ayudaReferencia" [valor]="de(o.ordenId).referencia" (valorChange)="escribir(o.ordenId, { referencia: $event })" [error]="intento() && !referenciaValida(o.ordenId) ? t.faltaReferencia : undefined" />
                  <ap-campo tipo="date" [etiqueta]="t.fecha" [valor]="de(o.ordenId).fecha" (valorChange)="escribir(o.ordenId, { fecha: $event })" [error]="intento() && !de(o.ordenId).fecha ? t.faltaFecha : undefined" />
                </fieldset>
              } @empty { <p>{{ t.sinOrdenes }}</p> }
            }
          }
          @if (aviso()) { <ap-alerta tono="error">{{ aviso() }}</ap-alerta> }
        }
      </div>
    </ap-dialogo>
  `,
  styles: `
    .cuerpo { display: grid; gap: var(--s3); }
    p { margin: 0; overflow-wrap: anywhere; }
    fieldset { display: grid; gap: var(--s3); min-width: 0; margin: 0; padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); }
    .id { font-family: var(--mono); font-size: .92em; color: var(--text-2); }
  `,
})
export class DialogoDeReenvio {
  private readonly api = reenvios()
  private readonly sesion = inject(Sesion)
  protected readonly t = textosDesembolsos.reenvio
  protected readonly fecha = fechaComoSeVe
  protected readonly firma = new FirmaAtada()
  /** Lo que quedó hecho, para que la bandeja lo diga y se vuelva a pedir. */
  readonly hecho = output<string>()
  protected readonly abierto = signal(false)
  protected readonly cargando = signal(false)
  protected readonly enviando = signal(false)
  protected readonly intento = signal(false)
  protected readonly estado = signal<EstadoDelReenvio | null>(null)
  protected readonly fallaDeCarga = signal<ErrorTraducido | null>(null)
  protected readonly aviso = signal('')
  private readonly escritos = signal<Record<string, Escrito>>({})
  private ordenId = ''

  /** Aprueba quien autoriza y no lo pidió; si no, quien ejecuta carga (o corrige) las constancias. */
  protected readonly modo = computed(() => {
    const e = this.estado()
    if (!e || e.impedimento) return e ? 'impedido' : 'nada'
    const mio = e.pedido?.pedidoPor === this.sesion.sujeto()
    if (e.pedido && !mio && this.sesion.puede('ENTREGA_AUTORIZAR')) return 'aprobar'
    if (e.pedido) return 'espera'
    return this.sesion.puede('ENTREGA_EJECUTAR') ? 'pedir' : 'mira'
  })
  protected readonly accion = computed(() => (this.modo() === 'pedir' ? this.t.pedir : this.modo() === 'aprobar' ? this.t.aprobar : this.t.listo))

  abrir(ordenId: string): void {
    this.ordenId = ordenId
    this.escritos.set({})
    this.intento.set(false)
    this.enviando.set(false)
    this.aviso.set('')
    this.firma.limpiar()
    this.abierto.set(true)
    void this.cargar()
  }

  protected async cargar(): Promise<void> {
    const orden = this.ordenId
    this.cargando.set(true)
    this.estado.set(null)
    this.fallaDeCarga.set(null)
    try {
      const e = await this.api.consultar(orden)
      if (orden === this.ordenId) this.estado.set(e)
    } catch (e) {
      if (orden === this.ordenId) this.fallaDeCarga.set(e as ErrorTraducido)
    } finally {
      if (orden === this.ordenId) this.cargando.set(false)
    }
  }

  protected de = (ordenId: string): Escrito => this.escritos()[ordenId] ?? { referencia: '', fecha: '' }
  protected escribir(ordenId: string, cambio: Partial<Escrito>): void {
    this.escritos.update((todos) => ({ ...todos, [ordenId]: { ...this.de(ordenId), ...cambio } }))
  }
  protected referenciaValida = (ordenId: string) => REFERENCIA.test(this.de(ordenId).referencia.trim())
  private atadura(e: EstadoDelReenvio): AtaduraDeDinero {
    return { acto: 'EMITIR_DESEMBOLSO', recurso: e.entregaId, monto: e.monto.monto, moneda: e.monto.moneda }
  }
  protected pedirCodigo(): void {
    const e = this.estado()
    if (e) this.firma.pedir(this.atadura(e))
  }

  protected async confirmar(): Promise<void> {
    const e = this.estado()
    const modo = this.modo()
    if (this.enviando() || this.cargando()) return
    if (!e || (modo !== 'pedir' && modo !== 'aprobar')) return this.abierto.set(false)
    this.intento.set(true)
    if (modo === 'pedir' && !e.ordenesPorDocumentar.every((o) => this.referenciaValida(o.ordenId) && this.de(o.ordenId).fecha)) return
    const cuentaId = e.cuentaDestino?.cuentaId
    if (modo === 'aprobar' && (!cuentaId || !this.firma.validar(this.t.faltaCodigo))) return
    this.enviando.set(true)
    this.aviso.set('')
    try {
      if (modo === 'pedir') {
        await this.api.pedir(e.ordenId, e.ordenesPorDocumentar.map((o) => ({ ordenId: o.ordenId, referencia: this.de(o.ordenId).referencia.trim(), fecha: this.de(o.ordenId).fecha })))
      } else {
        await firstValueFrom(this.firma.firmar(this.atadura(e), (evidencia) => this.api.aprobar(e.ordenId, e.pedido!.pedidoId, cuentaId!, evidencia)))
        this.firma.confirmada()
      }
      this.abierto.set(false)
      this.hecho.emit(modo === 'pedir' ? this.t.pedido : this.t.enviado)
    } catch (fallo) {
      if (modo === 'pedir') this.aviso.set((fallo as ErrorTraducido).mensaje)
      else {
        const d = this.firma.fallo(fallo, (f) => ({ mensaje: f.mensaje, campo: f.codigo?.startsWith('AP-CU04') ? 'codigo' : undefined }), this.t.faltaCodigo)
        this.aviso.set(d.tipo === 'sinConfirmar' ? this.t.sinRespuesta : (d.aviso ?? ''))
      }
    } finally {
      this.enviando.set(false)
    }
  }
}
