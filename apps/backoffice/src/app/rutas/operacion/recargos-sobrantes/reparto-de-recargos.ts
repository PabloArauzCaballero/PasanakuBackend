import { HttpErrorResponse } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Campo } from '@aportaya/ui/campo/campo'
import { Monto } from '@aportaya/ui/monto/monto'
import { mensajeDe } from '../../../nucleo/errores'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { repartoDeRecargosDe, type RepartoDeRecargos } from './dominio/cu29-reparto-de-recargos'
import { textosRecargosSobrantes } from './textos'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/
type Paso = 'preparar' | 'autorizar'

/** CU-29 · las dos firmas del reparto. Ocultar un botón no protege nada: el servidor exige el permiso y dos personas. */
@Component({
  selector: 'ap-reparto-de-recargos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, Campo, Monto],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Tesorería" [titulo]="t.titulo" [descripcion]="t.proposito" />
      @if (aviso()) { <ap-alerta tono="error">{{ aviso() }}</ap-alerta> }
      @if (hecho(); as h) {
        <ap-alerta tono="exito">{{ t.hecho[h.paso] }} <ap-monto [monto]="h.reparto.monto" moneda="BOB" /></ap-alerta>
      }
      <form (submit)="$event.preventDefault()" novalidate>
        <ap-campo [etiqueta]="t.grupo" [ayuda]="t.ayudaDelGrupo" [error]="errorDelGrupo()" [deshabilitado]="enviando()" [valor]="grupo()" (valorChange)="escribir($event)" />
        @if (confirmando(); as paso) {
          <p role="status">{{ t.confirmar[paso] }}</p>
          <div class="acciones">
            <ap-boton variante="primario" [deshabilitado]="enviando()" (pulsado)="enviar(paso)">{{ t.si }}</ap-boton>
            <ap-boton variante="fantasma" [deshabilitado]="enviando()" (pulsado)="confirmando.set(null)">{{ t.no }}</ap-boton>
          </div>
        } @else {
          <div class="acciones">
            @if (prepara()) { <ap-boton variante="primario" (pulsado)="pedir('preparar')">{{ t.preparar }}</ap-boton> }
            @if (autoriza()) { <ap-boton variante="primario" (pulsado)="pedir('autorizar')">{{ t.autorizar }}</ap-boton> }
          </div>
        }
      </form>
    </section>
  `,
  styles: `
    .pantalla, form { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); max-width: 40rem; }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s3); }
    p { margin: 0; }
  `,
})
export class RepartoDeRecargosSobrantes {
  protected readonly t = textosRecargosSobrantes
  private readonly sesion = inject(Sesion)
  private readonly servicio = repartoDeRecargosDe()
  protected readonly prepara = computed(() => this.sesion.puede('FONDO_ADMINISTRAR'))
  protected readonly autoriza = computed(() => this.sesion.puede('REPARTO_RECARGOS_AUTORIZAR'))
  protected readonly grupo = signal('')
  protected readonly errorDelGrupo = signal('')
  protected readonly aviso = signal('')
  protected readonly enviando = signal(false)
  protected readonly confirmando = signal<Paso | null>(null)
  protected readonly hecho = signal<{ paso: Paso; reparto: RepartoDeRecargos } | null>(null)

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }

  protected escribir(valor: string): void {
    this.grupo.set(valor)
    this.errorDelGrupo.set('')
    this.confirmando.set(null)
  }

  protected pedir(paso: Paso): void {
    this.aviso.set('')
    this.hecho.set(null)
    if (!UUID.test(this.grupo().trim().toLowerCase())) this.errorDelGrupo.set(this.t.grupoMalEscrito)
    else this.confirmando.set(paso)
  }

  protected async enviar(paso: Paso): Promise<void> {
    if (this.enviando()) return
    this.enviando.set(true)
    try {
      this.hecho.set({ paso, reparto: await this.servicio[paso](this.grupo().trim().toLowerCase()) })
    } catch (e) {
      const http = e instanceof HttpErrorResponse ? e : null
      this.aviso.set(mensajeDe(http?.error?.codigo, http?.status ?? 0))
    } finally {
      this.enviando.set(false)
      this.confirmando.set(null)
    }
  }
}
