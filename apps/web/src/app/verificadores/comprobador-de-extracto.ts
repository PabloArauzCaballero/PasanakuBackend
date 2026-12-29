import { httpResource } from '@angular/common/http'
import { afterNextRender, ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core'
import { takeUntilDestroyed } from '@angular/core/rxjs-interop'
import { ActivatedRoute, Router } from '@angular/router'
import type { SalidaComprobacionDeExtracto } from 'clientes/angular/nucleo-financiero'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Fecha, formatearDia } from '@aportaya/ui/fecha/fecha'
import { GATEWAY } from '../nucleo/gateway'

type Cotejo = 'sin-archivo' | 'leyendo' | 'original' | 'modificado' | 'ilegible'

/** Los mismos que ignora el servidor: al copiar de un PDF, el guion común suele volver largo. */
const SEPARADORES = /[\s\p{Pd}\p{Cf}\u2212]/gu

export async function huellaDe(archivo: Blob): Promise<string> {
  const resumen = await crypto.subtle.digest('SHA-256', await archivo.arrayBuffer())
  return Array.from(new Uint8Array(resumen), (b) => b.toString(16).padStart(2, '0')).join('')
}

/**
 * CU-15 — comprobar, sin cuenta, que un extracto lo emitió AportaYa.
 *
 * El QR trae el código después del `#`: se usa y se saca de la dirección, para que no quede en el historial. El archivo
 * no se sube: su huella se calcula acá y se compara con la que se guardó al emitirlo.
 */
@Component({
  selector: 'ap-comprobador-de-extracto',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo, EstadoDePantalla, Fecha],
  template: `
    <form (submit)="$event.preventDefault(); comprobar()">
      <ap-campo
        etiqueta="Código de verificación"
        ayuda="Está al pie del extracto. Son 20 letras y números; los guiones no hacen falta."
        autocompletar="off"
        [error]="error()"
        [(valor)]="codigo"
      />
      <ap-boton tipo="submit" variante="primario" [cargando]="resultado.isLoading()">Comprobar</ap-boton>
    </form>

    @if (consulta()) {
      <ap-estado-de-pantalla [recurso]="resultado" mensajeVacio="Escribí un código para comprobarlo." etiquetaDeCarga="Comprobando el extracto" (reintentar)="resultado.reload()">
        @if (resultado.hasValue() && resultado.value(); as r) {
          @if (r.autentico) {
            <ap-alerta tono="ok" titulo="Este código es de un extracto emitido por AportaYa">
              Se emitió el <ap-fecha [iso]="r.emitidoEn!" /> y cubre del {{ dia(r.desde!) }} al {{ dia(r.hasta!) }}. Si el tuyo dice otra cosa, fue modificado. El código no vence.
            </ap-alerta>

            <section class="archivo" aria-labelledby="titulo-del-archivo">
              <h2 id="titulo-del-archivo">¿Los importes son los originales?</h2>
              <p>El código no lo asegura: alguien pudo cambiar un número y dejar el código. Elegí el archivo que te mandaron y lo comparamos con el que emitimos. No sale de tu equipo.</p>
              <label for="archivo-del-extracto">Archivo del extracto (PDF o CSV)</label>
              <input id="archivo-del-extracto" type="file" accept=".pdf,.csv" (change)="cotejar(($any($event.target)).files?.[0], r.huellaDelArchivo!); $any($event.target).value = ''" />
              <div aria-live="polite">
                @switch (cotejo()) {
                  @case ('leyendo') { <p>Comparando el archivo…</p> }
                  @case ('original') { <ap-alerta tono="ok" titulo="El archivo es el original">No cambió desde que lo emitimos.</ap-alerta> }
                  @case ('modificado') { <ap-alerta tono="error" titulo="Este archivo no es el que emitimos">Fue modificado, o es otra descarga del mismo extracto. Pedile a quien te lo dio que te mande el archivo tal como lo bajó.</ap-alerta> }
                  @case ('ilegible') { <ap-alerta tono="error" titulo="No pudimos leer el archivo">Probá elegirlo de nuevo.</ap-alerta> }
                }
              </div>
            </section>
          } @else {
            <ap-alerta tono="error" titulo="No emitimos ningún extracto con ese código">Revisá que esté bien copiado. Si está igual que en el papel, no lo tomes como válido.</ap-alerta>
          }
        }
      </ap-estado-de-pantalla>
    }
  `,
  styles: `
    form { display: grid; gap: var(--s4); margin-bottom: var(--s5); }
    form ap-boton { justify-self: start; }
    .archivo { margin-top: var(--s5); }
    .archivo h2 { margin: 0 0 var(--s2); font-size: 1.2em; }
    .archivo label { display: block; margin: var(--s4) 0 var(--s1); font-weight: 600; color: var(--text-2); }
    .archivo input { display: block; width: 100%; min-height: var(--area-tactil); margin-bottom: var(--s4); color: var(--text); font: inherit; }
    .archivo input:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class ComprobadorDeExtracto {
  private readonly gateway = inject(GATEWAY)
  private readonly enrutador = inject(Router)
  private readonly ruta = inject(ActivatedRoute)
  protected readonly dia = formatearDia
  protected readonly codigo = signal('')
  protected readonly error = signal<string | undefined>(undefined)
  protected readonly consulta = signal<{ codigo: string } | undefined>(undefined)
  protected readonly cotejo = signal<Cotejo>('sin-archivo')
  private ultimoCotejo = 0

  protected readonly resultado = httpResource<SalidaComprobacionDeExtracto>(() => {
    const cuerpo = this.consulta()
    return cuerpo ? { url: `${this.gateway}/extractos/comprobacion`, method: 'POST', body: cuerpo } : undefined
  })

  constructor() {
    const alDestruir = inject(DestroyRef)
    // Del enrutador y no de `window.location`: escanear otro QR con la página abierta solo cambia lo de después del `#`, y
    // si se lo saca por fuera, el enrutador lo vuelve a poner en la dirección.
    afterNextRender(() => {
      this.ruta.fragment.pipe(takeUntilDestroyed(alDestruir)).subscribe((delQr) => {
        if (!delQr) return
        void this.enrutador.navigateByUrl(this.enrutador.url.split('#')[0]!, { replaceUrl: true })
        this.codigo.set(delQr)
        this.comprobar()
      })
    })
  }

  protected comprobar(): void {
    const codigo = this.codigo().trim()
    this.cotejo.set('sin-archivo')
    this.ultimoCotejo++
    if (codigo.replace(SEPARADORES, '').length !== 20) {
      this.error.set('El código tiene 20 letras y números. Fijate si falta o sobra alguno.')
      this.consulta.set(undefined)
      return
    }
    this.error.set(undefined)
    this.consulta.set({ codigo })
  }

  protected async cotejar(archivo: File | undefined, emitida: string): Promise<void> {
    const turno = ++this.ultimoCotejo
    if (!archivo) return this.cotejo.set('sin-archivo')
    this.cotejo.set('leyendo')
    let fin: Cotejo
    try {
      fin = (await huellaDe(archivo)) === emitida ? 'original' : 'modificado'
    } catch {
      fin = 'ilegible'
    }
    // Si mientras tanto eligió otro archivo u otro código, este resultado ya no es de lo que está mirando.
    if (turno === this.ultimoCotejo) this.cotejo.set(fin)
  }
}
