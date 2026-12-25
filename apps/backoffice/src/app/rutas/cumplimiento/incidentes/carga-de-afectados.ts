import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { crearAvisoALosAfectados, leerIdentificadores } from './dominio/afectados'
import { textosDeIncidente } from './textos'

/** CU-55 · cargar la lista de afectados. Solo identificadores; lo escrito se conserva si algo falla (regla 95.3). */
@Component({
  selector: 'ap-carga-de-afectados',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton],
  styleUrl: '../descargos/descargos.css',
  template: `
    <section class="tarjeta" aria-labelledby="t-carga">
      <h2 id="t-carga">{{ t.titulo }}</h2>
      <p class="aviso">{{ t.explicacion }}</p>
      @if (aviso(); as m) { <ap-alerta tono="error" role="alert">{{ m }}</ap-alerta> }
      <form (submit)="$event.preventDefault(); enviar()" novalidate>
        <ap-area-de-texto [etiqueta]="t.campo" [ayuda]="t.ayuda" [error]="error()" [deshabilitado]="enviando()" [(valor)]="texto" />
        <div class="acciones">
          <ap-boton variante="primario" tipo="submit" icono="enviar" [cargando]="enviando()" [deshabilitado]="enviando()">{{ enviando() ? t.enviando : t.enviar }}</ap-boton>
        </div>
      </form>
    </section>
  `,
})
export class CargaDeAfectados {
  readonly incidenteId = input.required<string>()
  readonly cargada = output<void>()
  protected readonly t = textosDeIncidente.carga
  private readonly api = crearAvisoALosAfectados()
  protected readonly texto = signal('')
  protected readonly enviando = signal(false)
  protected readonly error = signal<string | undefined>(undefined)
  protected readonly aviso = signal('')

  protected enviar(): void {
    if (this.enviando()) return
    const leido = leerIdentificadores(this.texto())
    this.error.set(leido.error)
    this.aviso.set('')
    if (leido.error) return
    this.enviando.set(true)
    this.api.cargar(this.incidenteId(), leido.ids).subscribe({
      next: () => this.cargada.emit(),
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
