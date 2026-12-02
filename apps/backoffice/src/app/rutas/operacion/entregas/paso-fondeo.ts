import { ChangeDetectionStrategy, Component, computed, inject, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { DesgloseDeCobro, type LineaDeCobro } from '@aportaya/ui/desglose-de-cobro/desglose-de-cobro'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { GrupoRadio, type OpcionDeRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { senalDeRed } from '../../../nucleo/senal-de-red'
import { Sesion } from '../../../nucleo/sesion'
import {
  crearMesaDeEntrega,
  ES_UUID,
  esFechaDeCalendario,
  METODOS_DE_DESEMBOLSO,
  type EntradaFondeoDelPozo,
  type SalidaFondeoDelPozo,
} from './dominio/cu22-cu28-mesa-de-entrega'
import { EnvioDeMesa } from './dominio/envio-de-mesa'
import { textosEntregas } from './textos'

const IDS = ['grupoId', 'periodoId', 'turnoId', 'cupoId', 'beneficiarioId'] as const
type Id = (typeof IDS)[number]

/**
 * Paso 1 · `fondearPozo` (CU-22). El pedido son SOLO identificadores: los importes los afirma `aportes` y la pantalla
 * los muestra tal como vienen (cadena decimal + moneda; no se suma ni se convierte nada en el cliente).
 */
@Component({
  selector: 'ap-paso-fondeo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo, ChipEstado, DesgloseDeCobro, DialogoDeConfirmacion, GrupoRadio],
  template: `
    <h2 class="titulo">{{ t.titulo }}</h2>
    <p class="ayuda">{{ t.ayuda }}</p>
    @if (!puede()) { <ap-alerta tono="info">{{ t.sinPermiso }}</ap-alerta> }
    @if (sinRed()) { <ap-alerta tono="aviso">{{ c.sinConexion }}</ap-alerta> }
    @if (envio.estado() === 'sinConfirmar') { <ap-alerta tono="aviso" [titulo]="c.sinConfirmar">{{ c.sinConfirmarAyuda }}</ap-alerta> }
    @if (envio.aviso(); as aviso) { <ap-alerta tono="error">{{ aviso }}</ap-alerta> }

    @if (envio.resultado(); as r) {
      <ap-alerta [tono]="conPendiente(r) ? 'aviso' : 'ok'">
        {{ r.esNuevo ? t.nuevo : t.repetido }} @if (conPendiente(r)) { {{ t.conPendiente }} }
      </ap-alerta>
      <p class="fila"><span>{{ t.entrega }}</span> <code class="id">{{ r.entregaId }}</code> <ap-chip-estado [tono]="conPendiente(r) ? 'aviso' : 'ok'">{{ conPendiente(r) ? t.estados.CON_PENDIENTE : t.estados.FONDEADO }}</ap-chip-estado></p>
      @if (monedaUnica(); as moneda) {
        <ap-desglose-de-cobro [titulo]="t.resultado" [lineas]="lineas()" [total]="r.pozo.monto" [moneda]="moneda" [nombreDelTotal]="t.total" />
        <p class="nota">{{ t.sumaNota }}</p>
      }
      <!-- R4-07 · con faltante la entrega queda bloqueada: no se ofrece autorizar; se puede volver a consultar el mismo fondeo. -->
      @if (conPendiente(r)) {
        <p class="nota">{{ t.conPendienteQueHacer }}</p>
        <div class="acciones"><ap-boton variante="secundario" icono="historial" [cargando]="envio.bloqueado()" (pulsado)="envio.pedirConfirmacion()">{{ t.consultarDeNuevo }}</ap-boton></div>
      } @else {
        <div class="acciones"><ap-boton variante="primario" icono="flechaDerecha" (pulsado)="fondeado.emit(r)">{{ t.seguir }}</ap-boton></div>
      }
    } @else {
      <form (submit)="$event.preventDefault(); revisar()" novalidate>
        <div class="rejilla">
          @for (id of IDS; track id) {
            <ap-campo [etiqueta]="t.campos[id]" [ayuda]="c.uuidAyuda" [error]="errorDe(id)" [deshabilitado]="envio.bloqueado()" [valor]="valores[id]()" (valorChange)="escribir(id, $event)" autocompletar="off" />
          }
        </div>
        <fieldset class="bloque" [disabled]="envio.bloqueado()">
          <ap-grupo-radio [etiqueta]="t.metodo" [opciones]="opciones" [elegido]="metodo()" (elegidoChange)="elegirMetodo($event)" />
        </fieldset>
        <p class="nota">{{ t.sinEfectivo }}</p>
        @if (errorMetodo()) { <p class="error-campo" role="alert">{{ errorMetodo() }}</p> }
        <ap-campo [etiqueta]="t.fecha" tipo="date" [ayuda]="t.fechaAyuda" [error]="errorFecha()" [deshabilitado]="envio.bloqueado()" [valor]="fecha()" (valorChange)="escribirFecha($event)" />
        <div class="acciones">
          <ap-boton variante="primario" tipo="submit" icono="enviar" [cargando]="envio.bloqueado()" [deshabilitado]="envio.bloqueado()">
            {{ envio.estado() === 'sinConfirmar' ? c.reintentar : envio.bloqueado() ? t.enviando : t.enviar }}
          </ap-boton>
        </div>
      </form>
    }
    <ap-dialogo-de-confirmacion [titulo]="envio.resultado() ? t.refondeoTitulo : t.confirmarTitulo" [descripcion]="envio.resultado() ? t.refondeoTexto + ' ' + textoDeConfirmacion() : textoDeConfirmacion()" [textoDeConfirmar]="t.confirmar" [textoDeCancelar]="c.cancelar" [cargando]="envio.bloqueado()" [abierto]="envio.dialogoAbierto()" (abiertoChange)="$event || envio.cancelar()" (confirmar)="fondear()" />
  `,
  styleUrl: './paso.css',
})
export class PasoFondeo {
  protected readonly t = textosEntregas.fondeo
  protected readonly c = textosEntregas.comun
  protected readonly IDS = IDS
  readonly fondeado = output<SalidaFondeoDelPozo>()
  private readonly mesa = crearMesaDeEntrega()
  protected readonly envio = new EnvioDeMesa<SalidaFondeoDelPozo>()
  protected readonly sinRed = senalDeRed()
  private readonly sesion = inject(Sesion)
  protected readonly puede = computed(() => this.sesion.puede('ENTREGA_EJECUTAR'))
  protected readonly opciones: OpcionDeRadio[] = METODOS_DE_DESEMBOLSO.map((valor) => ({ valor, texto: this.t.metodos[valor] }))

  protected readonly valores = Object.fromEntries(IDS.map((id) => [id, signal('')])) as Record<Id, ReturnType<typeof signal<string>>>
  protected readonly metodo = signal<string | null>(null)
  protected readonly fecha = signal('')
  private readonly erroresLocales = signal<Partial<Record<Id, string>>>({})
  protected readonly errorMetodo = signal('')
  protected readonly errorFecha = signal('')

  /** Todas las líneas en la moneda del pozo; si el servidor mezclara monedas no se muestra un total engañoso. */
  protected readonly monedaUnica = computed(() => {
    const r = this.envio.resultado()
    if (!r) return null
    const m = r.pozo.moneda
    return [r.confirmado, r.cubiertoMutual, r.cubiertoEmpresa, r.pendiente].every((d) => d.moneda === m) ? m : null
  })
  protected readonly lineas = computed<LineaDeCobro[]>(() => {
    const r = this.envio.resultado()
    if (!r) return []
    const L = this.t.lineas
    // R4-06 · las cuatro partes del pozo; el total es el pozo que afirma el servidor (no se suma en el cliente).
    return [
      { concepto: L.confirmado, monto: r.confirmado.monto },
      { concepto: L.cubiertoMutual, monto: r.cubiertoMutual.monto },
      { concepto: L.cubiertoEmpresa, monto: r.cubiertoEmpresa.monto, detalle: this.t.detalleEmpresa },
      { concepto: L.pendiente, monto: r.pendiente.monto },
    ]
  })
  /** R4-09 · el diálogo repite completos los identificadores que se van a mandar. */
  protected readonly textoDeConfirmacion = computed(() => `${this.t.confirmarTexto} ${IDS.map((id) => `${this.t.campos[id]}: ${this.valores[id]().trim().toLowerCase()}`).join(' · ')}.`)

  protected conPendiente(r: SalidaFondeoDelPozo): boolean {
    return String(r.estado) === 'CON_PENDIENTE'
  }

  protected errorDe(id: Id): string {
    return this.erroresLocales()[id] || this.envio.erroresDelServidor()[id] || ''
  }

  /** R4-18 · al cambiar un campo, sus errores (del cliente y del servidor) ya no describen lo escrito. */
  protected escribir(id: Id, valor: string): void {
    this.valores[id].set(valor)
    this.erroresLocales.update((e) => ({ ...e, [id]: '' }))
    this.envio.olvidarError(id)
    if (id === 'grupoId') this.envio.olvidarError('periodoId')
  }

  protected elegirMetodo(valor: string | null): void {
    this.metodo.set(valor)
    this.errorMetodo.set('')
  }

  protected escribirFecha(valor: string): void {
    this.fecha.set(valor)
    this.errorFecha.set('')
  }

  /** Valida en el cliente lo que el contrato declara (uuid, enum, date) y recién entonces pide confirmación. */
  protected revisar(): void {
    const errores: Partial<Record<Id, string>> = {}
    for (const id of IDS) if (!ES_UUID.test(this.valores[id]().trim())) errores[id] = this.c.uuidError
    this.erroresLocales.set(errores)
    this.errorMetodo.set(this.metodo() ? '' : this.t.metodoRequerido)
    this.errorFecha.set(esFechaDeCalendario(this.fecha().trim()) ? '' : this.t.fechaError)
    if (Object.keys(errores).length || this.errorMetodo() || this.errorFecha()) return
    this.envio.pedirConfirmacion()
  }

  protected fondear(): void {
    const v = (id: Id) => this.valores[id]().trim().toLowerCase()
    const entrada: EntradaFondeoDelPozo = {
      grupoId: v('grupoId'),
      periodoId: v('periodoId'),
      turnoId: v('turnoId'),
      cupoId: v('cupoId'),
      beneficiarioId: v('beneficiarioId'),
      metodoDesembolso: this.metodo() as EntradaFondeoDelPozo['metodoDesembolso'],
      fechaProgramada: this.fecha().trim(),
    }
    this.envio.enviar(() => this.mesa.fondear(entrada))
    // Lo validado ya no tiene errores locales que mostrar, salga como salga el envío.
    this.erroresLocales.set({})
  }
}
