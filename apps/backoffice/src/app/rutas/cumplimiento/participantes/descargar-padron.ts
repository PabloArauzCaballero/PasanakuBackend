import { ChangeDetectionStrategy, Component, DestroyRef, inject, input, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Alerta } from '@aportaya/ui/alerta/alerta';
import { Boton } from '@aportaya/ui/boton/boton';
import type { EntradaExportacionParticipantes } from 'clientes/angular/identidad/model/entradaExportacionParticipantes';
import type { ErrorTraducido } from '../../../nucleo/errores';
import { guardarArchivo } from '../../contabilidad/estados/guardar-archivo';
import { crearDescargaDelPadron, justificacionValida } from '../dominio/cu134-participantes';
import { textosParticipantes } from '../textos-participantes';

const T = textosParticipantes;
const CORTE = /\nAVISO: archivo recortado a (\d+) filas/;

/** CU-134 · descarga enmascarada del padrón. La arma el servidor, que deja el rastro de cada persona. */
@Component({
  selector: 'ap-descargar-padron',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton],
  template: `
    <ap-boton icono="descargar" [cargando]="bajando()" (pulsado)="bajar()">{{ t.descargar }}</ap-boton>
    <p class="ayuda">{{ t.ayudaDescarga }}</p>
    @if (fallo(); as f) {
      <ap-alerta tono="error" [titulo]="t.falloDescarga">{{ f }}</ap-alerta>
    }
    <p class="listo" role="status">{{ listo() }}</p>
    @if (recortado(); as filas) {
      <ap-alerta tono="aviso" [titulo]="t.recortado">{{ t.avisoRecortado(filas) }}</ap-alerta>
    }
  `,
  styles: `
    :host { display: grid; gap: var(--s2); justify-items: start; }
    p { margin: 0; font: var(--t-ayuda); color: var(--text-2); }
    .listo:empty { display: none; }
  `,
})
export class DescargarPadron {
  readonly justificacion = input.required<string>();
  readonly estado = input('');
  readonly faltaJustificacion = output<void>();

  private readonly pedir = crearDescargaDelPadron();
  private readonly alDestruir = inject(DestroyRef);
  protected readonly t = T;
  protected readonly bajando = signal(false);
  protected readonly fallo = signal('');
  protected readonly listo = signal('');
  protected readonly recortado = signal('');

  protected bajar(): void {
    if (this.bajando()) return;
    this.fallo.set('');
    this.listo.set('');
    this.recortado.set('');
    if (!justificacionValida(this.justificacion())) {
      this.faltaJustificacion.emit();
      return;
    }
    const cuerpo: EntradaExportacionParticipantes = { justificacion: this.justificacion().trim() };
    const estado = this.estado();
    if (estado) cuerpo.estado = estado as EntradaExportacionParticipantes['estado'];
    this.bajando.set(true);
    this.pedir(cuerpo)
      .pipe(takeUntilDestroyed(this.alDestruir))
      .subscribe({
        next: (archivo) => {
          this.bajando.set(false);
          if (guardarArchivo(archivo, 'padron-de-participantes.csv')) this.listo.set(T.descargado);
          else this.fallo.set(T.sinGuardar);
          // El servidor cierra con una línea de aviso el archivo que no entró entero.
          void archivo.text().then((t) => this.recortado.set(CORTE.exec(t)?.[1] ?? ''));
        },
        error: (e: ErrorTraducido) => {
          this.bajando.set(false);
          this.fallo.set(e.estado === 429 ? T.topeDeDescarga : e.mensaje);
        },
      });
  }
}
