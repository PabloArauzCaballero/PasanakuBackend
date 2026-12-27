import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Boton } from '@aportaya/ui/boton/boton';
import { Campo } from '@aportaya/ui/campo/campo';
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla';
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones';
import type { EntradaBusquedaParticipantes } from 'clientes/angular/identidad/model/entradaBusquedaParticipantes';
import type { PaginaDeParticipantes } from 'clientes/angular/identidad/model/paginaDeParticipantes';
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista';
import { MarcoDeCumplimiento } from '../compartido/marco';
import { directorioDe, directorioVacio, justificacionValida } from '../dominio/cu134-participantes';
import { textosParticipantes } from '../textos-participantes';
import { DescargarPadron } from './descargar-padron';
import { TablaDeParticipantes } from './tabla-de-participantes';

const T = textosParticipantes;
const POR_PAGINA = 20;
type Cursor = { antesDe: string; antesDeId: string };

/**
 * CU-134 · el padrón de participantes. Datos mínimos (código, nombre abreviado, estado y marcas), sin contacto: el
 * contacto enmascarado está en la ficha. Listar exige justificación; sin ella no sale ninguna petición. Las páginas van
 * por cursor (fecha de registro + id). El permiso lo vuelve a decidir el servidor (`PARTICIPANTES_LEER`).
 */
@Component({
  selector: 'ap-directorio-de-participantes',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    MarcoDeCumplimiento,
    Campo,
    Boton,
    ListaDeOpciones,
    EstadoDePantalla,
    TablaDeParticipantes,
    DescargarPadron,
  ],
  template: `
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="t.proposito" icono="persona">
      <form class="busqueda" (submit)="$event.preventDefault(); buscar()">
        <ap-campo [etiqueta]="t.codigoPublico" [(valor)]="codigo" autocompletar="off" />
        <ap-campo [etiqueta]="t.telefono" tipo="tel" [(valor)]="telefono" autocompletar="off" />
        <ap-lista-de-opciones
          [etiqueta]="t.estadoDeLaCuenta"
          [opciones]="estados"
          [textoVacio]="t.todos"
          [(valor)]="estado"
        />
        <ap-campo
          class="ancho"
          [etiqueta]="t.justificacion"
          [ayuda]="t.ayudaJustificacion"
          [(valor)]="justificacion"
          [error]="errorJustificacion()"
        />
        <ap-boton
          variante="primario"
          tipo="submit"
          icono="buscar"
          [cargando]="directorio.isLoading()"
          >{{ t.buscar }}</ap-boton
        >
      </form>
      <ap-descargar-padron
        [justificacion]="justificacion()"
        [estado]="estado()"
        (faltaJustificacion)="errorJustificacion.set(t.errorJustificacion)"
      />
      @if (consulta()) {
        <ap-estado-de-pantalla
          [recurso]="directorio"
          [vacio]="vacio"
          [mensajeVacio]="t.vacio"
          explicacionVacio="Todavía no hay participantes registrados. Cuando se registre la primera persona aparece acá."
          motivoVacio="porFiltro"
          [etiquetaDeCarga]="t.cargando"
          (reintentar)="directorio.reload()"
        >
          @if (directorio.hasValue() && directorio.value(); as pagina) {
            <ap-tabla-de-participantes [filas]="pagina.filas" />
          }
        </ap-estado-de-pantalla>
        @if (cursores().length || haySiguiente()) {
          <nav class="paginas" [attr.aria-label]="t.paginas">
            <ap-boton tamano="sm" [deshabilitado]="!cursores().length" (pulsado)="anterior()">{{
              t.anterior
            }}</ap-boton>
            <span aria-live="polite">{{ t.pagina }} {{ cursores().length + 1 }}</span>
            <ap-boton tamano="sm" [deshabilitado]="!haySiguiente()" (pulsado)="siguiente()">{{
              t.siguiente
            }}</ap-boton>
          </nav>
        }
      } @else {
        <p class="indicacion">{{ t.sinBuscar }}</p>
      }
    </ap-marco-de-cumplimiento>
  `,
  styles: `
    .busqueda {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(14rem, 1fr));
      gap: var(--s3);
      align-items: end;
    }
    .ancho {
      grid-column: 1 / -1;
    }
    .paginas {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: var(--s3);
      color: var(--text-2);
    }
    .indicacion {
      margin: 0;
      color: var(--text-2);
    }
  `,
})
export class DirectorioDeParticipantes {
  constructor() {
    inject(ExplicadorDeVista).fijar(T.proposito);
  }
  protected readonly t = T;
  protected readonly estados = Object.entries(T.estados).map(([valor, texto]) => ({ valor, texto }));
  protected readonly codigo = signal('');
  protected readonly telefono = signal('');
  protected readonly estado = signal('');
  protected readonly justificacion = signal('');
  protected readonly errorJustificacion = signal<string | undefined>(undefined);
  private readonly filtro = signal<EntradaBusquedaParticipantes | null>(null);
  protected readonly cursores = signal<Cursor[]>([]);
  protected readonly consulta = computed(() => {
    const filtro = this.filtro();
    return filtro ? { ...filtro, ...this.cursores().at(-1) } : null;
  });
  protected readonly directorio = directorioDe(this.consulta);
  protected readonly vacio = (p: PaginaDeParticipantes) => directorioVacio(p);
  protected readonly haySiguiente = computed(
    () => this.directorio.hasValue() && this.directorio.value().filas.length === POR_PAGINA,
  );

  protected buscar(): void {
    if (!justificacionValida(this.justificacion())) {
      this.errorJustificacion.set(T.errorJustificacion);
      return;
    }
    this.errorJustificacion.set(undefined);
    const cuerpo: EntradaBusquedaParticipantes = {
      justificacion: this.justificacion().trim(),
      limite: POR_PAGINA,
    };
    if (this.codigo().trim()) cuerpo.codigoPublico = this.codigo().trim();
    if (this.telefono().trim()) cuerpo.telefonoE164 = this.telefono().trim();
    if (this.estado()) cuerpo.estado = this.estado() as EntradaBusquedaParticipantes['estado'];
    this.cursores.set([]);
    this.filtro.set(cuerpo);
  }

  protected siguiente(): void {
    const ultima = this.directorio.hasValue() ? this.directorio.value().filas.at(-1) : undefined;
    if (!ultima) return;
    this.cursores.update((c) => [
      ...c,
      { antesDe: ultima.fechaRegistro, antesDeId: ultima.usuarioId },
    ]);
  }

  protected anterior(): void {
    this.cursores.update((c) => c.slice(0, -1));
  }
}
