import { ChangeDetectionStrategy, Component, computed, effect, input, model, output, signal, type WritableSignal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { Campo } from '@aportaya/ui/campo/campo'
import { Interruptor } from '@aportaya/ui/interruptor/interruptor'
import { crearApiDelSocio } from '../../nucleo/api-del-socio'
import { ClaveDeOperacion } from '../../nucleo/clave-de-operacion'
import type { ErrorTraducido } from '../../nucleo/errores'
import { errorDeFormulario, type ErrorDeFormulario } from '../../nucleo/errores-de-campo'
import { borradorDe, CAMPOS_DE_SUCURSAL, coordenada, enElMapa, entradaDe, faltasDe, type Borrador, type CampoDeSucursal, type Sucursal, type Tramo } from './dominio/sucursales'
import { EditorDeHorario } from './editor-de-horario'

const POR_CODIGO: Partial<Record<string, CampoDeSucursal>> = { 'AP-CU168-02': 'horario', 'AP-CU168-03': 'nombre' }

/**
 * CU-168 · alta y edición de una sucursal. La ubicación se toma del navegador (con permiso de la persona) o se escribe;
 * es la del local, un dato público del negocio. Lo escrito se conserva ante un error y el botón se bloquea al enviar.
 */
@Component({
  selector: 'ap-formulario-de-sucursal',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CajonLateral, Campo, EditorDeHorario, Interruptor],
  template: `
    <ap-cajon-lateral [titulo]="sucursal() ? 'Editar sucursal' : 'Nueva sucursal'" [(abierto)]="abierto">
      <form novalidate (submit)="$event.preventDefault(); guardar()">
        <ap-campo etiqueta="Nombre" [(valor)]="b.nombre" [error]="errorDe('nombre')" (valorChange)="error.set(null)" ayuda="Cómo la reconoce el cliente: «Centro», «Zona Sur»." />
        <ap-campo etiqueta="Dirección" [(valor)]="b.direccion" [error]="errorDe('direccion')" (valorChange)="error.set(null)" />
        <ap-campo etiqueta="Ciudad" [(valor)]="b.ciudad" [error]="errorDe('ciudad')" (valorChange)="error.set(null)" />
        <ap-campo etiqueta="Referencia" [(valor)]="b.referencia" [error]="errorDe('referencia')" (valorChange)="error.set(null)" ayuda="Cómo llegar. Opcional." />
        <div class="ubicacion" role="group" aria-label="Ubicación">
          <ap-boton variante="secundario" icono="ubicacion" [cargando]="ubicando()" (pulsado)="ubicar()">Usar mi ubicación actual</ap-boton>
          <p class="ayuda">Hacelo parado en la sucursal, o escribí las coordenadas.</p>
          <div class="par">
            <ap-campo etiqueta="Latitud" modoDeEntrada="text" marcador="-16.495545" [(valor)]="b.latitud" (valorChange)="error.set(null)" />
            <ap-campo etiqueta="Longitud" modoDeEntrada="text" marcador="-68.133623" [(valor)]="b.longitud" (valorChange)="error.set(null)" />
          </div>
          @if (errorDe('ubicacion'); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
          @if (avisoDeUbicacion(); as a) { <ap-alerta tono="aviso">{{ a }}</ap-alerta> }
          @if (mapa(); as m) { <a [href]="m" target="_blank" rel="noopener noreferrer">Ver el punto en el mapa (se abre aparte)</a> }
        </div>
        <ap-editor-de-horario [tramos]="horario()" [error]="errorDe('horario')" (tramosChange)="horario.set($event); error.set(null)" />
        @if (sucursal()) { <ap-interruptor [(activo)]="activa">Abierta para retirar compras</ap-interruptor> }
        @if (sucursal() && !activa()) { <ap-alerta tono="info">Deja de ofrecerse en las compras nuevas. Las que ya eligieron esta sucursal la conservan: entregalas igual.</ap-alerta> }
        @if (error(); as e) { @if (!e.campo) { <ap-alerta tono="error">{{ e.mensaje }}</ap-alerta> } }
      </form>
      <ap-boton acciones variante="fantasma" [deshabilitado]="enviando()" (pulsado)="abierto.set(false)">Cancelar</ap-boton>
      <ap-boton acciones variante="primario" icono="guardar" [cargando]="enviando()" (pulsado)="guardar()">{{ enviando() ? 'Guardando…' : sucursal() ? 'Guardar cambios' : 'Crear sucursal' }}</ap-boton>
    </ap-cajon-lateral>
  `,
  styles: `
    form { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }
    .ubicacion { display: grid; grid-template-columns: minmax(0, 1fr); justify-items: start; gap: var(--s2); }
    .par { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--s4); width: 100%; }
    .ayuda { margin: 0; font: var(--t-ayuda); color: var(--text-3); }
    a { display: inline-flex; align-items: center; min-height: var(--area-tactil); color: var(--brand-texto); }
    a:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class FormularioDeSucursal {
  private readonly api = crearApiDelSocio()
  private readonly clave = new ClaveDeOperacion()
  readonly sucursal = input<Sucursal | null>(null)
  readonly abierto = model(false)
  readonly guardada = output<{ sucursal: Sucursal; nueva: boolean }>()
  protected readonly b: Record<Exclude<keyof Borrador, 'horario'>, WritableSignal<string>> = {
    nombre: signal(''), direccion: signal(''), ciudad: signal(''), referencia: signal(''), latitud: signal(''), longitud: signal(''),
  }
  protected readonly horario = signal<Tramo[]>([])
  protected readonly activa = signal(true)
  protected readonly enviando = signal(false)
  protected readonly ubicando = signal(false)
  protected readonly avisoDeUbicacion = signal<string | null>(null)
  protected readonly intentado = signal(false)
  protected readonly error = signal<ErrorDeFormulario<CampoDeSucursal> | null>(null)
  private readonly borrador = computed<Borrador>(() => ({
    nombre: this.b.nombre(), direccion: this.b.direccion(), ciudad: this.b.ciudad(), referencia: this.b.referencia(), latitud: this.b.latitud(), longitud: this.b.longitud(), horario: this.horario(),
  }))
  private readonly faltas = computed(() => faltasDe(this.borrador()))
  protected readonly mapa = computed(() => {
    const lat = coordenada(this.b.latitud(), 90)
    const lon = coordenada(this.b.longitud(), 180)
    return lat && lon ? enElMapa(lat, lon) : null
  })

  constructor() {
    effect(() => {
      if (!this.abierto()) return
      const s = this.sucursal()
      const { horario, ...textos } = borradorDe(s)
      for (const k of Object.keys(textos) as (keyof typeof textos)[]) this.b[k].set(textos[k])
      this.horario.set(horario)
      this.activa.set(s?.estado !== 'INACTIVA')
      this.intentado.set(false)
      this.error.set(null)
      this.avisoDeUbicacion.set(null)
    })
  }

  protected errorDe(campo: CampoDeSucursal): string | undefined {
    const e = this.error()
    if (e?.campo === campo) return e.mensaje
    return this.intentado() ? this.faltas()[campo] : undefined
  }

  protected ubicar(): void {
    if (this.ubicando()) return
    const sinPermiso = 'No pudimos leer tu ubicación. Revisá el permiso del navegador o escribí las coordenadas.'
    if (!('geolocation' in navigator)) return this.avisoDeUbicacion.set(sinPermiso)
    this.ubicando.set(true)
    this.avisoDeUbicacion.set(null)
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        this.ubicando.set(false)
        this.b.latitud.set(coordenada(String(coords.latitude), 90) ?? '')
        this.b.longitud.set(coordenada(String(coords.longitude), 180) ?? '')
        const metros = Math.round(coords.accuracy)
        if (metros > 100) this.avisoDeUbicacion.set(`La ubicación puede estar corrida unos ${metros} metros. Comprobala en el mapa antes de guardar.`)
      },
      () => {
        this.ubicando.set(false)
        this.avisoDeUbicacion.set(sinPermiso)
      },
      { enableHighAccuracy: true, timeout: 15_000 },
    )
  }

  protected guardar(): void {
    if (this.enviando()) return
    this.intentado.set(true)
    if (Object.keys(this.faltas()).length > 0) return
    this.enviando.set(true)
    this.error.set(null)
    const actual = this.sucursal()
    const entrada = entradaDe(this.borrador())
    const envio = actual ? this.api.editarSucursal(actual.sucursalId, { ...entrada, estado: this.activa() ? 'ACTIVA' : 'INACTIVA' }, this.clave.valor(actual.sucursalId)) : this.api.crearSucursal(entrada, this.clave.valor())
    envio.subscribe({
      next: (sucursal) => {
        this.clave.cerrar()
        this.enviando.set(false)
        this.guardada.emit({ sucursal, nueva: !actual })
        this.abierto.set(false)
      },
      error: (e: ErrorTraducido) => {
        this.clave.cerrar(e)
        this.enviando.set(false)
        this.error.set(errorDeFormulario(e, POR_CODIGO, CAMPOS_DE_SUCURSAL))
      },
    })
  }
}
