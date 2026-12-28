import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDeSeccion } from '@aportaya/ui/cabecera-de-seccion/cabecera-de-seccion'
import { Campo } from '@aportaya/ui/campo/campo'
import { CodigoCopiable } from '@aportaya/ui/codigo-copiable/codigo-copiable'
import type { Enlace } from '../dominio/cu185-enlaces'
import { textosEnlaces } from '../textos'
import { aPng, comoDataUri, descargar, dibujarQr, type ColoresDelQr } from './dibujo-del-qr'

const t = textosEnlaces

function coloresDelTema(): ColoresDelQr {
  const estilo = getComputedStyle(document.documentElement)
  const de = (nombre: string) => estilo.getPropertyValue(nombre).trim()
  return { tinta: de('--ink') || 'black', papel: de('--white') || 'white', marca: de('--g700') || 'black' }
}

/** El QR tal cual se descarga: lo que se ve es el mismo archivo que va a la imprenta. */
@Component({
  selector: 'ap-tarjeta-de-qr',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDeSeccion, Campo, CodigoCopiable],
  template: `
    <ap-cabecera-de-seccion [titulo]="t.qr.titulo" />
    @if (dibujo(); as svg) {
      @if (enlace().situacion !== 'ACTIVO') { <ap-alerta tono="aviso">{{ t.qr.noAbre }}</ap-alerta> }
      <img [src]="uri()" [alt]="'QR del enlace ' + enlace().nombre + '. ' + t.qr.noPaga + '.'" width="1000" height="1280" />
      <ap-campo [etiqueta]="t.qr.texto" [ayuda]="t.qr.ayudaTexto" [(valor)]="texto" />
      <div class="acciones">
        <ap-boton icono="descargar" variante="primario" (pulsado)="bajarPng(svg)">{{ t.qr.bajarPng }}</ap-boton>
        <ap-boton icono="descargar" (pulsado)="bajarSvg(svg)">{{ t.qr.bajarSvg }}</ap-boton>
      </div>
      @if (errorPng()) { <ap-alerta tono="error">{{ t.qr.errorPng }}</ap-alerta> }
      <ap-codigo-copiable [valor]="enlace().urlCorta!" nombre="el enlace para compartir" />
    } @else {
      <ap-alerta tono="aviso">{{ t.sinDominio }}</ap-alerta>
    }
  `,
  styles: `
    /* Columna con mínimo cero y botones que parten su texto: sin eso, una letra más ancha empuja la página en un teléfono. */
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; --boton-texto-ajuste: normal; }
    img { display: block; width: 100%; max-width: 18rem; height: auto; border-radius: var(--r-md); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
  `,
})
export class TarjetaDeQr {
  protected readonly t = t
  readonly enlace = input.required<Enlace>()
  /** Más de 30 letras no entran en la banda. */
  protected readonly texto = signal('')
  protected readonly errorPng = signal(false)
  protected readonly dibujo = computed(() => {
    const url = this.enlace().urlDelQr
    return url ? dibujarQr(url, this.texto().slice(0, 30), coloresDelTema()) : null
  })
  protected readonly uri = computed(() => comoDataUri(this.dibujo() ?? ''))

  protected bajarSvg(svg: string): void {
    descargar(new Blob([svg], { type: 'image/svg+xml' }), `qr-${this.enlace().codigo}.svg`)
  }

  protected async bajarPng(svg: string): Promise<void> {
    this.errorPng.set(false)
    try {
      descargar(await aPng(svg), `qr-${this.enlace().codigo}.png`)
    } catch {
      this.errorPng.set(true)
    }
  }
}
