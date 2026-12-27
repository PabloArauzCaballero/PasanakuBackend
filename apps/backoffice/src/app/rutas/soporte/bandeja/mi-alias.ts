import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { ALIAS_MAXIMO } from '../dominio/cu161-tickets'
import { textosDeSoporte } from '../textos'

/** Cómo me ven mis compañeros. Presentacional: quien lo aloja guarda y dice si falló. */
@Component({
  selector: 'ap-mi-alias',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Campo],
  template: `
    @if (editando()) {
      <form (submit)="$event.preventDefault(); guardar()">
        <ap-campo [etiqueta]="t.etiqueta" [ayuda]="t.ayuda" [(valor)]="borrador" [deshabilitado]="guardando()" [error]="error()" />
        <ap-boton tipo="submit" variante="secundario" [cargando]="guardando()">{{ t.guardar }}</ap-boton>
      </form>
    } @else {
      <ap-boton variante="fantasma" tamano="sm" icono="persona" (pulsado)="abrir()">{{ alias() }} · {{ t.cambiar }}</ap-boton>
    }
  `,
  styles: `
    form { display: flex; flex-wrap: wrap; align-items: flex-end; gap: var(--s3); }
    ap-campo { flex: 1 1 calc(var(--s7) * 5); min-width: 0; }
  `,
})
export class MiAlias {
  protected readonly t = textosDeSoporte.alias
  readonly alias = input.required<string>()
  readonly guardando = input(false)
  readonly fallo = input<string>()
  readonly guardado = output<string>()
  readonly editando = signal(false)
  protected readonly borrador = signal('')
  private readonly intento = signal(false)
  protected readonly error = computed(() => (this.intento() && !this.valido() ? this.t.falta : this.fallo()))
  private readonly valido = () => {
    const n = this.borrador().trim().length
    return n >= 2 && n <= ALIAS_MAXIMO
  }

  protected abrir(): void {
    this.borrador.set(this.alias())
    this.intento.set(false)
    this.editando.set(true)
  }

  protected guardar(): void {
    this.intento.set(true)
    if (this.valido() && !this.guardando()) this.guardado.emit(this.borrador().trim())
  }
}
