import { ChangeDetectionStrategy, Component, input, model } from '@angular/core';
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto';
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio';
import type { HechosParaLaPersona } from 'clientes/angular/identidad/model/hechosParaLaPersona';
import { textosDeMedida as T } from '../textos-de-medida';

type Relacion = HechosParaLaPersona['relacionConCumplimiento'];

/** Lo que falta para mandar los hechos; `null` si está completo. */
export function errorDeHechos(relacion: string | null, texto: string): string | null {
  if (!relacion) return T.errorRelacion;
  return relacion === 'NINGUNA' && texto.trim().length < 50 ? T.errorHechos : null;
}

/** Con relación con Cumplimiento, o sin saberlo, no va texto propio. */
export function hechosDe(relacion: string, texto: string): HechosParaLaPersona {
  return relacion === 'NINGUNA'
    ? { relacionConCumplimiento: relacion as Relacion, texto: texto.trim() }
    : { relacionConCumplimiento: relacion as Relacion };
}

/** CU-134 · los campos de lo que la persona va a leer; los usan proponer y escribir después. */
@Component({
  selector: 'ap-hechos-para-la-persona',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, GrupoRadio],
  template: `
    <ap-grupo-radio [etiqueta]="T.relacion" [opciones]="relaciones" [(elegido)]="relacion" />
    @if (relacion() === 'NINGUNA') {
      <ap-area-de-texto
        [etiqueta]="T.hechos"
        [ayuda]="T.ayudaHechos"
        [maximo]="2000"
        [(valor)]="texto"
        [error]="error()"
      />
    } @else {
      @if (relacion()) {
        <p>{{ T.general }}</p>
      }
      @if (error(); as e) {
        <p class="error" role="alert">{{ e }}</p>
      }
    }
  `,
  styles: `
    :host {
      display: grid;
      gap: var(--s3);
    }
    p {
      margin: 0;
    }
    .error {
      color: var(--err-texto);
      font: var(--t-ayuda);
    }
  `,
})
export class HechosDeLaPersona {
  readonly relacion = model<string | null>(null);
  readonly texto = model('');
  readonly error = input<string>();

  protected readonly T = T;
  protected readonly relaciones = Object.entries(T.relaciones).map(([valor, texto]) => ({
    valor,
    texto,
  }));
}
