import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import type { Observable } from 'rxjs'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { CabeceraDeSeccion } from '@aportaya/ui/cabecera-de-seccion/cabecera-de-seccion'
import { Campo } from '@aportaya/ui/campo/campo'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import type { Tono } from '@aportaya/ui/tono/tono'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { crearCotizacionesDelDolar, desvioLegible, legible, motivoValido, normalizar, PEDIDO_VACIO, validarPedido, type CampoDelPedido, type CotizacionManual, type CotizacionesDelDolar, type ErroresDelPedido, type OperacionesSinCotizacion } from '../dominio/cu30-cotizacion-del-dolar'
import { textosCotizacion } from './textos-cotizacion'

const TONOS: Record<CotizacionManual['estado'], Tono> = { PEDIDA: 'aviso', AUTORIZADA: 'ok', RECHAZADA: 'neutro', REEMPLAZADA: 'neutro' }
/** Hoy en La Paz, que es el día que cuenta para la cotización. */
const hoyEnLaPaz = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'America/La_Paz' }).format(new Date())

/**
 * Condición 102 · la cotización del dólar con que se miden las operaciones: la oficial y lo cargado a mano por dos personas.
 * Quien la pidió no ve los botones de resolver; el servidor lo vuelve a exigir (AP-CU30-10).
 */
@Component({
  selector: 'ap-pantalla-de-cotizacion-del-dolar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, CabeceraDePagina, CabeceraDeSeccion, Campo, ChipEstado, Dialogo, DialogoDeConfirmacion, Esqueleto, EstadoDeError, EstadoVacio, Fecha],
  templateUrl: './pantalla-de-cotizacion-del-dolar.html',
  styleUrl: './pantalla-de-cotizacion-del-dolar.scss',
})
export class PantallaDeCotizacionDelDolar {
  protected readonly t = textosCotizacion
  protected readonly TONOS = TONOS
  protected readonly legible = legible
  protected readonly desvioLegible = desvioLegible
  private readonly api = crearCotizacionesDelDolar()
  protected readonly datos = signal<CotizacionesDelDolar | null>(null)
  protected readonly error = signal<ErrorTraducido | null>(null)
  /** Aparte de lo demás: si cumplimiento no contesta, la cotización se puede ver y cargar igual. */
  protected readonly sinMedir = signal<OperacionesSinCotizacion | 'cargando' | 'error'>('cargando')
  protected readonly aviso = signal('')
  protected readonly vencida = computed(() => {
    const d = this.datos()
    return d !== null && (!d.oficial || d.oficial.sirveHasta < hoyEnLaPaz())
  })

  protected readonly abierto = signal(false)
  protected readonly pedido = signal({ ...PEDIDO_VACIO })
  protected readonly errores = signal<ErroresDelPedido>({})
  protected readonly errorAlPedir = signal('')
  protected readonly enviando = signal(false)
  /** La que se está corrigiendo; sin ella, el formulario pide una nueva. */
  protected readonly corrige = signal<CotizacionManual | null>(null)
  protected readonly motivoDeCorregir = signal('')
  protected readonly descripcionDelFormulario = computed(() => {
    const c = this.corrige()
    return c ? this.t.corregirAyuda(legible(c.bolivianosPorDolar)) : this.t.ayudaFormulario
  })
  protected readonly errorDeCorregir = signal('')

  protected readonly elegida = signal<CotizacionManual | null>(null)
  protected readonly autorizando = signal(false)
  protected readonly rechazando = signal(false)
  protected readonly motivo = signal('')
  protected readonly errorDeMotivo = signal('')
  protected readonly errorAlResolver = signal('')

  constructor() {
    inject(ExplicadorDeVista).fijar(textosCotizacion.proposito)
    this.recargar()
  }

  protected recargar(): void {
    this.error.set(null)
    this.api.cargar().subscribe({ next: (d) => this.datos.set(d), error: (e: ErrorTraducido) => this.error.set(e) })
    this.contar()
  }

  protected contar(): void {
    this.sinMedir.set('cargando')
    this.api.sinMedir().subscribe({ next: (n) => this.sinMedir.set(n), error: () => this.sinMedir.set('error') })
  }

  protected abrirFormulario(corrige: CotizacionManual | null = null): void {
    this.corrige.set(corrige)
    this.motivoDeCorregir.set('')
    this.errorDeCorregir.set('')
    this.pedido.set({ ...PEDIDO_VACIO, fecha: corrige?.fecha ?? hoyEnLaPaz() })
    this.errores.set({})
    this.errorAlPedir.set('')
    this.aviso.set('')
    this.abierto.set(true)
  }

  protected editar(campo: CampoDelPedido, valor: string): void {
    this.pedido.update((p) => ({ ...p, [campo]: valor }))
    this.errores.update((e) => ({ ...e, [campo]: undefined }))
  }

  protected pedir(): void {
    if (this.enviando()) return
    const cuerpo = normalizar(this.pedido())
    const errores = validarPedido(cuerpo, this.t.errores)
    this.errores.set(errores)
    this.errorAlPedir.set('')
    const corrige = this.corrige()
    const sinMotivo = corrige !== null && !motivoValido(this.motivoDeCorregir())
    this.errorDeCorregir.set(sinMotivo ? this.t.errores.motivo : '')
    if (sinMotivo || Object.keys(errores).length) return
    this.enviando.set(true)
    this.api.pedir(corrige ? { ...cuerpo, corrige: { cotizacionId: corrige.id, motivo: this.motivoDeCorregir().trim() } } : cuerpo).subscribe({
      next: () => {
        this.enviando.set(false)
        this.abierto.set(false)
        this.aviso.set(this.t.pedida)
        this.recargar()
      },
      // Lo escrito queda: un rechazo o una red caída no obligan a cargar todo de nuevo.
      error: (e: ErrorTraducido) => {
        this.enviando.set(false)
        if (e.codigo === 'AP-CU30-08' || e.codigo === 'AP-CU30-09' || e.codigo === 'AP-CU30-12') this.errores.set({ fecha: e.mensaje })
        else this.errorAlPedir.set(e.mensaje)
      },
    })
  }

  protected elegir(c: CotizacionManual, como: 'autorizar' | 'rechazar'): void {
    this.elegida.set(c)
    this.aviso.set('')
    this.errorAlResolver.set('')
    this.motivo.set('')
    this.errorDeMotivo.set('')
    ;(como === 'autorizar' ? this.autorizando : this.rechazando).set(true)
  }

  protected autorizar(c: CotizacionManual): void {
    if (c.exigeMotivo && !this.hayMotivo()) return
    this.resolver(this.api.autorizar(c.id, c.exigeMotivo ? this.motivo().trim() : undefined), this.t.autorizada)
  }

  protected rechazar(c: CotizacionManual): void {
    if (this.hayMotivo()) this.resolver(this.api.rechazar(c.id, this.motivo().trim()), this.t.rechazada)
  }

  private hayMotivo(): boolean {
    const vale = motivoValido(this.motivo())
    this.errorDeMotivo.set(vale ? '' : this.t.motivoCorto)
    return vale
  }

  private resolver(accion: Observable<CotizacionManual>, hecho: string): void {
    if (this.enviando()) return
    this.enviando.set(true)
    accion.subscribe({
      next: () => {
        this.cerrarDialogos()
        this.aviso.set(hecho)
        this.recargar()
      },
      error: (e: ErrorTraducido) => {
        this.cerrarDialogos()
        this.errorAlResolver.set(e.mensaje)
        this.recargar()
      },
    })
  }

  private cerrarDialogos(): void {
    this.enviando.set(false)
    this.autorizando.set(false)
    this.rechazando.set(false)
  }
}
