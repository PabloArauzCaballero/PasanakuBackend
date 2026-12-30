import { computed, signal } from '@angular/core';
import { accionesDeParticipantes } from '../dominio/cu134-acciones';
import { textosDeMedida as T } from '../textos-de-medida';

/**
 * CU-134 · las razones que la persona lee al confirmarse la medida. Van solo si su caso se le explica (hechos aprobados,
 * todos con texto): con el texto general el servidor las rechaza. Si no se puede saber, se ofrecen y decide el servidor.
 */
export function razonesDeDecision() {
  const api = accionesDeParticipantes();
  const texto = signal('');
  const seExplica = signal<boolean | null | undefined>(undefined);
  return {
    texto,
    seEscriben: computed(() => seExplica() === true || seExplica() === null),
    ayuda: computed(() => (seExplica() === null ? T.ayudaRazonesSinDato : T.ayudaRazones)),
    validas: computed(() => {
      const largo = texto().trim().length;
      if (seExplica() === true) return largo >= 50;
      return seExplica() === false || (seExplica() === null && (largo === 0 || largo >= 50));
    }),
    paraEnviar: (): string | undefined =>
      seExplica() === false ? undefined : texto().trim() || undefined,
    cargar(expedienteId: string): void {
      texto.set('');
      seExplica.set(undefined);
      api.consultar(expedienteId).subscribe({
        next: (e) => {
          const hechos = (e.textosParaLaPersona ?? []).filter(
            (t) => t.tipo === 'HECHOS' && t.revision === 'APROBADO',
          );
          seExplica.set(hechos.length > 0 && hechos.every((t) => !!t.texto));
        },
        error: () => seExplica.set(null),
      });
    },
  };
}
