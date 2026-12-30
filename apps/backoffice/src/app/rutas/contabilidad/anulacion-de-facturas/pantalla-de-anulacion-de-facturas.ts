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
import { Monto } from '@aportaya/ui/monto/monto'
import type { Tono } from '@aportaya/ui/tono/tono'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { crearAnulacionDeFacturas, FORMULARIO_VACIO, motivoDeAnulacionValido, validarAnulacion, type ErroresDeAnulacion, type FormularioDeAnulacion, type PedidoAnulacion, type PedidosAnulacion } from '../dominio/cu32-anulacion-de-facturas'
import { textosAnulacion } from './textos-anulacion'

const TONOS: Record<PedidoAnulacion['estado'], Tono> = { PEDIDA: 'aviso', APROBADA: 'ok', RECHAZADA: 'neutro' }

/** CU-32 · anular una factura entre dos personas. Quien la pidió no ve los botones de resolver; el servidor lo vuelve a exigir. */
@Component({
  selector: 'ap-pantalla-de-anulacion-de-facturas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, CabeceraDePagina, CabeceraDeSeccion, Campo, ChipEstado, Dialogo, DialogoDeConfirmacion, Esqueleto, EstadoDeError, EstadoVacio, Fecha, Monto],
  templateUrl: './pantalla-de-anulacion-de-facturas.html',
  styleUrl: './pantalla-de-anulacion-de-facturas.scss',
})
export class PantallaDeAnulacionDeFacturas {
  protected readonly t = textosAnulacion
  protected readonly TONOS = TONOS
  private readonly sesion = inject(Sesion)
  private readonly api = crearAnulacionDeFacturas()
  protected readonly puedePedir = computed(() => this.sesion.puede('FACTURA_ANULACION_PEDIR'))
  protected readonly puedeResolver = computed(() => this.sesion.puede('FACTURA_ANULACION_APROBAR'))
  protected readonly datos = signal<PedidosAnulacion | null>(null)
  protected readonly error = signal<ErrorTraducido | null>(null)
  protected readonly aviso = signal('')
  protected readonly enviando = signal(false)
  protected readonly formulario = signal({ ...FORMULARIO_VACIO })
  protected readonly errores = signal<ErroresDeAnulacion>({})
  protected readonly errorAlEnviar = signal('')
  protected readonly elegido = signal<PedidoAnulacion | null>(null)
  protected readonly aprobando = signal(false)
  protected readonly rechazando = signal(false)
  protected readonly motivo = signal('')
  protected readonly errorDeMotivo = signal('')

  constructor() {
    inject(ExplicadorDeVista).fijar(textosAnulacion.proposito)
    this.recargar()
  }

  protected recargar(): void {
    this.error.set(null)
    this.api.cargar().subscribe({ next: (d) => this.datos.set(d), error: (e: ErrorTraducido) => this.error.set(e) })
  }

  protected editar(campo: keyof FormularioDeAnulacion, valor: string): void {
    this.formulario.update((f) => ({ ...f, [campo]: valor }))
    this.errores.update((e) => ({ ...e, [campo]: undefined }))
  }

  protected pedir(): void {
    const f = this.formulario()
    const errores = validarAnulacion(f, this.t.errores)
    this.errores.set(errores)
    if (Object.keys(errores).length) return
    const cuerpo = { numeroFactura: Number(f.numeroFactura), sucursal: Number(f.sucursal), puntoVenta: Number(f.puntoVenta), motivo: f.motivo.trim() }
    this.enviar(this.api.pedir(cuerpo), this.t.pedida, () => this.formulario.set({ ...FORMULARIO_VACIO }))
  }

  protected elegir(p: PedidoAnulacion, como: 'aprobar' | 'rechazar'): void {
    this.elegido.set(p)
    this.motivo.set('')
    this.errorDeMotivo.set('')
    ;(como === 'aprobar' ? this.aprobando : this.rechazando).set(true)
  }

  protected aprobar(p: PedidoAnulacion): void {
    this.enviar(this.api.aprobar(p.id), this.t.aprobada)
  }

  protected rechazar(p: PedidoAnulacion): void {
    const vale = motivoDeAnulacionValido(this.motivo(), 500)
    this.errorDeMotivo.set(vale ? '' : this.t.motivoCorto)
    if (vale) this.enviar(this.api.rechazar(p.id, this.motivo().trim()), this.t.rechazada)
  }

  /** Lo escrito queda si falla: un rechazo o una red caída no obligan a cargar todo de nuevo. */
  private enviar(accion: Observable<PedidoAnulacion>, hecho: string, despues: () => void = () => undefined): void {
    if (this.enviando()) return
    this.enviando.set(true)
    this.aviso.set('')
    this.errorAlEnviar.set('')
    const cerrar = () => {
      this.enviando.set(false)
      this.aprobando.set(false)
      this.rechazando.set(false)
    }
    accion.subscribe({
      next: () => {
        cerrar()
        despues()
        this.aviso.set(hecho)
        this.recargar()
      },
      error: (e: ErrorTraducido) => {
        cerrar()
        this.errorAlEnviar.set(e.mensaje)
        this.recargar()
      },
    })
  }
}
