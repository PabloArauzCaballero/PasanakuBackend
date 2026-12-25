import { ChangeDetectionStrategy, Component, effect, input, output, signal, untracked } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { Casilla } from '@aportaya/ui/casilla/casilla'
import type { TipoDeDato } from 'clientes/angular/cumplimiento'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { crearAvisoALosAfectados, leerIdentificadores } from './dominio/afectados'
import { textosDeIncidente, tiposDeDato } from './textos'

/** CU-55 · cargar la lista de afectados. Solo identificadores; lo escrito se conserva si algo falla (regla 95.3). */
@Component({
  selector: 'ap-carga-de-afectados',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, Campo, Casilla],
  styleUrl: '../descargos/descargos.css',
  template: `
    <section class="tarjeta" aria-labelledby="t-carga">
      <h2 id="t-carga">{{ t.titulo }}</h2>
      <p class="aviso">{{ t.explicacion }}</p>
      @if (aviso(); as m) { <ap-alerta tono="error" role="alert">{{ m }}</ap-alerta> }
      <form (submit)="$event.preventDefault(); enviar()" novalidate>
        <ap-area-de-texto [etiqueta]="t.campo" [ayuda]="t.ayuda" [error]="error()" [deshabilitado]="enviando()" [(valor)]="texto" />
        <fieldset class="bloque" [disabled]="enviando()" [attr.aria-describedby]="sinDatos() ? 'datos-error' : 'datos-ayuda'">
          <legend>{{ t.datos }}</legend>
          <p class="aviso" id="datos-ayuda">{{ t.datosAyuda }}</p>
          <div class="casillas">
            @for (d of tipos; track d.valor) { <ap-casilla [marcada]="datos().includes(d.valor)" [deshabilitada]="enviando()" (marcadaChange)="marcar(d.valor, $event)">{{ d.texto }}</ap-casilla> }
          </div>
        </fieldset>
        @if (sinDatos()) { <p class="error-campo" id="datos-error" role="alert">{{ t.sinDatos }}</p> }
        <ap-campo [etiqueta]="t.desde" tipo="date" [deshabilitado]="enviando()" [(valor)]="desde" />
        <div class="acciones">
          <ap-boton variante="primario" tipo="submit" icono="enviar" [cargando]="enviando()" [deshabilitado]="enviando()">{{ enviando() ? t.enviando : t.enviar }}</ap-boton>
        </div>
      </form>
    </section>
  `,
  styles: `legend { padding: 0; font-weight: 600; color: var(--text-2); } .casillas { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, 18rem), 1fr)); }`,
})
export class CargaDeAfectados {
  readonly incidenteId = input.required<string>()
  readonly cargada = output<void>()
  /** Cuántas veces releyó la pantalla. */
  readonly lectura = input(0)
  protected readonly t = textosDeIncidente.carga
  private readonly api = crearAvisoALosAfectados()
  protected readonly texto = signal('')
  protected readonly tipos = tiposDeDato
  protected readonly datos = signal<TipoDeDato[]>([])
  protected readonly desde = signal('')
  protected readonly sinDatos = signal(false)
  protected readonly enviando = signal(false)
  protected readonly error = signal<string | undefined>(undefined)
  protected readonly aviso = signal('')

  constructor() {
    // Ya se leyó lo que quedó: «no sabemos si quedó guardado» dejó de ser cierto.
    effect(() => {
      this.lectura()
      untracked(() => this.aviso.set(''))
    })
  }

  protected marcar(tipo: TipoDeDato, marcada: boolean): void {
    this.datos.update((d) => (marcada ? [...d, tipo] : d.filter((x) => x !== tipo)))
    this.sinDatos.set(false)
  }

  protected enviar(): void {
    if (this.enviando()) return
    const leido = leerIdentificadores(this.texto())
    this.error.set(leido.error)
    this.aviso.set('')
    this.sinDatos.set(this.datos().length === 0)
    if (leido.error || this.sinDatos()) return
    this.enviando.set(true)
    this.api.cargar(this.incidenteId(), { usuarioIds: leido.ids, datos: this.datos(), ...(this.desde() ? { desde: this.desde() } : {}) }).subscribe({
      next: () => {
        this.enviando.set(false)
        this.texto.set('')
        this.datos.set([])
        this.desde.set('')
        this.cargada.emit()
      },
      error: (x: unknown) => {
        const e = traducirError(x)
        this.enviando.set(false)
        // El rechazo de la lista es del campo; lo demás no lo arregla escribir otra cosa.
        if (e.codigo === 'AP-CU55-05' || e.estado === 400) this.error.set(e.mensaje)
        else this.aviso.set(e.sinConexion || e.tiempoAgotado ? textosDeIncidente.sinConfirmar : e.mensaje)
      },
    })
  }
}
