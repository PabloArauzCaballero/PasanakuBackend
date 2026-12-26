package bo.aportaya.entregas;

import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import bo.aportaya.entregas.dominio.puertos.TitularDelTurno;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

/**
 * DOBLE de {@code aportes} para las pruebas del fondeo (regla 65).
 *
 * <p>Cumple el contrato real en tres niveles —correcto, limite, invalido— y se declara como lo que
 * es: ninguna prueba que lo use verifica al servicio real. El contrato real se ejercita en
 * {@code AdaptadoresDelPozoTest} contra un servidor HTTP local. El fondeo ya no le pregunta a
 * {@code garantia} (F2.L2.M01): no hay doble de respaldo porque no hay dependencia que simular.
 */
final class DoblesDelPozo {

    private DoblesDelPozo() {}

    /** aportes: devuelve lo que se le cargue; vacio = caido. */
    /**
     * DOBLE de {@code grupos}: el dueño de hoy de cada turno. Por omision contesta lo mismo que la copia local; {@code seFue}
     * es lo que contesta cuando esa persona se retiro, {@code pasoA} cuando el cupo es de otra, y {@code seCae} es sin respuesta.
     */
    static final class Titulares implements TitularDelTurno {

        private final Function<UUID, Optional<UUID>> copia;
        private Optional<Respuesta> forzada = Optional.empty();
        private boolean caido;
        final AtomicInteger consultas = new AtomicInteger();

        Titulares(Function<UUID, Optional<UUID>> copia) {
            this.copia = copia;
        }

        void seFue() {
            forzada = Optional.of(new Respuesta(Optional.empty()));
        }

        void pasoA(UUID participanteId) {
            forzada = Optional.of(new Respuesta(Optional.of(participanteId)));
        }

        void seCae() {
            caido = true;
        }

        void vuelve() {
            caido = false;
            forzada = Optional.empty();
        }

        @Override
        public Optional<Respuesta> delTurno(UUID turnoId) {
            consultas.incrementAndGet();
            if (caido) {
                return Optional.empty();
            }
            return forzada.or(() ->
                    Optional.of(new Respuesta(Optional.of(copia.apply(turnoId).orElseGet(UUID::randomUUID)))));
        }
    }

    static final class Aportes implements RecaudoDelPozo {

        private Optional<Recaudo> respuesta = Optional.empty();
        private boolean sinObligaciones;
        final AtomicInteger consultas = new AtomicInteger();

        /** Contesta que todavia no hay obligaciones en el periodo (AP-CU21-05). */
        void sinObligaciones() {
            this.sinObligaciones = true;
        }

        void responde(Recaudo recaudo) {
            this.sinObligaciones = false;
            this.respuesta = Optional.of(recaudo);
        }

        void seCae() {
            this.respuesta = Optional.empty();
        }

        @Override
        public Optional<Recaudo> consultar(UUID periodoId) {
            consultas.incrementAndGet();
            if (sinObligaciones) {
                throw new PeriodoSinObligaciones(periodoId);
            }
            return respuesta;
        }
    }
}
