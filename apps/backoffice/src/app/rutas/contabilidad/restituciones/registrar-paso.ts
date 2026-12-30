import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Campo } from '@aportaya/ui/campo/campo'
import { aCadenaDelContrato, CampoMonto } from '@aportaya/ui/campo-monto/campo-monto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { montoComoSeVe } from '../../operacion/comun/como-se-ve'
import { esMas, pasosPosibles, restitucionesDe, sumaDe, type ActoDeRestitucion, type EntradaActoDeRestitucion, type Restitucion, type TipoDePaso } from '../dominio/cu245-restituciones'
import { errorLeido } from '../listado/paginas-por-numero'
import { PagosDelAcuerdo, type PagoEscrito } from './pagos-del-acuerdo'
import { textosRestituciones } from './textos'

const T = textosRestituciones.dialogo
const MOTIVO_MINIMO = 20
const PAGO_VACIO: PagoEscrito = { venceEn: '', monto: '' }
/** El contrato distingue lo que entra (sin signo) de lo que sale: es el mismo par. */
const deEntrada = (d: Restitucion['falta']) => d as unknown as EntradaActoDeRestitucion['importe']
/** El día de hoy en Bolivia, como lo cuenta el servidor. */
const hoy = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'America/La_Paz' }).format(new Date())

/** CU-245, primer acto: registrar un paso o la corrección de uno. Solo pide; lo autoriza otra persona. */
@Component({
  selector: 'ap-registrar-paso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Campo, CampoMonto, Dialogo, ListaDeOpciones, PagosDelAcuerdo],
  template: `
    <ap-dialogo [titulo]="corrige() ? t.corregir : t.titulo" [textoDeConfirmar]="t.confirmar" [cargando]="enviando()" [hayCambiosSinGuardar]="hayCambios()" [(abierto)]="abierto" (confirmar)="registrar()">
      <div class="campos">
        <p>{{ corrige() ? t.corregirExplica : t.explica }}</p>
        @if (!corrige()) { <ap-lista-de-opciones [etiqueta]="t.tipo" [opciones]="opciones()" [(valor)]="tipo" [error]="error().tipo" /> }
        @if (tipo() === 'PAGO') { <ap-campo-monto [etiqueta]="t.importe" [ayuda]="t.ayudaImporte" [(valor)]="importe" [error]="error().importe" /> }
        @else if (fijo(); as f) { <p>{{ t.importe }}: <strong>{{ f }}</strong></p> }
        @if (esCobro()) { <ap-campo tipo="date" [etiqueta]="t.recibido" [(valor)]="recibido" [error]="error().recibido" /> }
        @if (tipo() === 'ACUERDO') {
          <ap-pagos-del-acuerdo [(pagos)]="pagos" />
          @if (error().pagos; as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
          <ap-campo tipo="number" modoDeEntrada="numeric" [etiqueta]="t.tolerancia" [(valor)]="tolerancia" [error]="error().tolerancia" />
        }
        <ap-campo [etiqueta]="t.constancia" [ayuda]="t.ayudaConstancia" [(valor)]="constancia" [error]="error().constancia" />
        <ap-area-de-texto [etiqueta]="t.motivo" [ayuda]="t.ayudaMotivo" [maximo]="300" [(valor)]="motivo" [error]="error().motivo" />
        @if (rechazo(); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
      </div>
    </ap-dialogo>
  `,
  styles: `
    .campos { display: grid; gap: var(--s4); min-width: 0; }
    p { margin: 0; }
  `,
})
export class RegistrarPaso {
  readonly restitucion = input.required<Restitucion>()
  readonly hecho = output<void>()
  protected readonly t = T
  protected readonly abierto = signal(false)
  protected readonly corrige = signal<ActoDeRestitucion | null>(null)
  protected readonly tipo = signal('')
  protected readonly importe = signal('')
  protected readonly recibido = signal('')
  protected readonly constancia = signal('')
  protected readonly motivo = signal('')
  protected readonly tolerancia = signal('')
  protected readonly pagos = signal<readonly PagoEscrito[]>([PAGO_VACIO])
  protected readonly enviando = signal(false)
  protected readonly rechazo = signal<string | null>(null)
  private readonly reviso = signal(false)
  private readonly servicio = restitucionesDe()

  protected readonly opciones = computed(() => pasosPosibles(this.restitucion()).map((valor) => ({ valor, texto: textosRestituciones.opciones[valor] })))
  protected readonly esCobro = computed(() => this.tipo() === 'RECUPERADA' || this.tipo() === 'PAGO')
  /** Salvo en un pago parcial, el importe no se elige: es todo lo que falta, o el del paso que se corrige. */
  protected readonly fijo = computed(() => {
    const dinero = this.corrige()?.importe ?? (this.tipo() ? this.restitucion().falta : null)
    return dinero ? montoComoSeVe(dinero) : null
  })
  protected readonly hayCambios = computed(() => [this.tipo(), this.importe(), this.recibido(), this.constancia(), this.motivo()].some((v) => v.trim() !== ''))
  private readonly cuotas = computed(() => this.pagos().map((p) => ({ venceEn: p.venceEn, monto: aCadenaDelContrato(p.monto) ?? '' })))
  private readonly errores = computed(() => {
    const falta = this.restitucion().falta
    const monto = aCadenaDelContrato(this.importe())
    const dias = Number(this.tolerancia())
    return {
      tipo: !this.corrige() && !this.tipo() ? T.faltaTipo : undefined,
      importe: this.tipo() === 'PAGO' && (!monto || !esMas(monto, '0.00') || esMas(monto, falta.monto)) ? T.faltaImporte : undefined,
      recibido: this.esCobro() && (!this.recibido() || this.recibido() > hoy()) ? T.faltaFecha : undefined,
      constancia: this.constancia().trim() ? undefined : T.faltaConstancia,
      motivo: this.motivo().trim().length < MOTIVO_MINIMO ? T.faltaMotivo : undefined,
      tolerancia: this.tipo() === 'ACUERDO' && !(/^\d{1,2}$/.test(this.tolerancia().trim()) && dias <= 30) ? T.faltaTolerancia : undefined,
      pagos: this.tipo() === 'ACUERDO' ? this.errorDePagos(falta) : undefined,
    }
  })
  /** Recién se señala después del primer intento: nadie quiere el formulario en rojo antes de escribir. */
  protected readonly error = computed((): Partial<ReturnType<typeof this.errores>> => (this.reviso() ? this.errores() : {}))

  abrir(corrige: ActoDeRestitucion | null = null): void {
    this.corrige.set(corrige)
    for (const s of [this.tipo, this.importe, this.recibido, this.constancia, this.motivo, this.tolerancia]) s.set('')
    this.pagos.set([PAGO_VACIO])
    this.reviso.set(false)
    this.rechazo.set(null)
    this.abierto.set(true)
  }

  private errorDePagos(falta: Restitucion['falta']): string | undefined {
    const c = this.cuotas()
    if (c.some((p) => !p.monto || !esMas(p.monto, '0.00') || !p.venceEn || p.venceEn < hoy())) return T.faltanPagos
    const suma = sumaDe(c.map((p) => p.monto))
    return suma === falta.monto ? undefined : T.noSuma(montoComoSeVe({ ...falta, monto: suma }), montoComoSeVe(falta))
  }

  private acto(): EntradaActoDeRestitucion {
    const corrige = this.corrige()
    const comun = { motivo: this.motivo().trim(), comprobante: this.constancia().trim() }
    if (corrige) return { ...comun, tipo: 'CORRECCION' as EntradaActoDeRestitucion['tipo'], importe: deEntrada(corrige.importe), corrigeId: corrige.id }
    const tipo = this.tipo() as TipoDePaso & EntradaActoDeRestitucion['tipo']
    const falta = this.restitucion().falta
    return {
      ...comun,
      tipo,
      importe: deEntrada(tipo === 'PAGO' ? { ...falta, monto: aCadenaDelContrato(this.importe())! } : falta),
      ...(this.esCobro() ? { recibidoEn: this.recibido() } : {}),
      ...(tipo === 'ACUERDO' ? { toleranciaDias: Number(this.tolerancia()), cuotas: this.cuotas() } : {}),
    }
  }

  protected async registrar(): Promise<void> {
    if (this.enviando()) return
    this.reviso.set(true)
    if (Object.values(this.errores()).some(Boolean)) return
    this.enviando.set(true)
    this.rechazo.set(null)
    try {
      await this.servicio.pedir(this.restitucion().reversoId, this.acto())
      this.abierto.set(false)
      this.hecho.emit()
    } catch (e) {
      this.rechazo.set(errorLeido(e).mensaje)
    } finally {
      this.enviando.set(false)
    }
  }
}
