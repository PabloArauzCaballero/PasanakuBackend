import {
  ChangeDetectionStrategy,
  Component,
  computed,
  input,
  output,
  signal,
} from '@angular/core';
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto';
import { Dialogo } from '@aportaya/ui/dialogo/dialogo';
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio';
import {
  traducirErrorDeGobierno,
  type ErrorDeGobierno,
} from '../../sistemas/dominio/errores-de-gobierno';
import { accionesDeParticipantes } from '../dominio/cu134-acciones';
import { textosDeMedida as T } from '../textos-de-medida';
import { errorDeHechos, HechosDeLaPersona, hechosDe } from './hechos-para-la-persona';

export type PasoDeTexto = 'escribir' | 'aprobar' | 'devolver' | 'avisar';

/** CU-134 · escribir los hechos, aprobarlos o devolverlos, y registrar el aviso entregado a mano. */
@Component({
  selector: 'ap-dialogo-de-texto',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Dialogo, ErrorDeEnvio, HechosDeLaPersona],
  template: `
    <ap-dialogo
      [titulo]="T[paso()]"
      [textoDeConfirmar]="enviando() ? T.guardando : T[paso()]"
      [cargando]="enviando()"
      [confirmarDeshabilitado]="enviando()"
      [puedeDescartar]="puedeCerrar"
      [abierto]="true"
      (confirmar)="enviar()"
      (cancelar)="cerrado.emit()"
    >
      @if (efecto(); as texto) {
        <p>{{ texto }}</p>
      }
      @if (paso() === 'escribir') {
        <ap-hechos-para-la-persona [(relacion)]="relacion" [(texto)]="texto" [error]="falta()" />
      }
      @if (paso() === 'devolver') {
        <ap-area-de-texto
          [etiqueta]="T.observacion"
          [maximo]="500"
          [(valor)]="texto"
          [error]="falta()"
        />
      }
      <ap-error-de-envio [error]="error()" />
    </ap-dialogo>
  `,
})
export class DialogoDeTexto {
  readonly paso = input.required<PasoDeTexto>();
  readonly expedienteId = input.required<string>();
  readonly cerrado = output<void>();
  readonly hecho = output<void>();

  protected readonly T = T;
  private readonly api = accionesDeParticipantes();
  protected readonly relacion = signal<string | null>(null);
  protected readonly texto = signal('');
  protected readonly falta = signal<string | undefined>(undefined);
  protected readonly error = signal<ErrorDeGobierno | null>(null);
  protected readonly enviando = signal(false);
  protected readonly puedeCerrar = () => !this.enviando();
  protected readonly efecto = computed(
    () =>
      ({
        escribir: null,
        aprobar: T.efectoAprobar,
        devolver: T.efectoDevolver,
        avisar: T.efectoAvisar,
      })[this.paso()],
  );

  protected enviar(): void {
    if (this.enviando()) return;
    const falta = this.validar();
    this.falta.set(falta);
    this.error.set(null);
    if (falta) return;
    this.enviando.set(true);
    this.pedido().subscribe({
      next: () => {
        this.enviando.set(false);
        this.hecho.emit();
      },
      error: (e: unknown) => {
        this.enviando.set(false);
        this.error.set(traducirErrorDeGobierno(e, T.fallaAlGuardar));
      },
    });
  }

  private validar(): string | undefined {
    if (this.paso() === 'escribir') {
      return errorDeHechos(this.relacion(), this.texto()) ?? undefined;
    }
    return this.paso() === 'devolver' && !this.texto().trim() ? T.errorObservacion : undefined;
  }

  private pedido() {
    const id = this.expedienteId();
    switch (this.paso()) {
      case 'escribir':
        return this.api.escribirHechos(id, hechosDe(this.relacion() ?? '', this.texto()));
      case 'aprobar':
        return this.api.revisarHechos(id, { aprobado: true });
      case 'devolver':
        return this.api.revisarHechos(id, { aprobado: false, observacion: this.texto().trim() });
      case 'avisar':
        return this.api.registrarAviso(id, new Date().toISOString());
    }
  }
}
