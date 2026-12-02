package bo.aportaya.grupos.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * CU-137 · ADR-059 · El orden de cobro por la calificacion interna (decision del usuario 2026-12-01/02).
 *
 * <ol>
 *   <li>Quien tiene historial cobra antes que quien no lo tiene, sea cual sea su puntaje: «no se sabe» no es «bueno»
 *       ni «malo», y la regla lo manda al final.
 *   <li>Entre quienes tienen historial, el mejor puntaje cobra primero.
 *   <li>Entre quienes NO tienen historial: la posicion en el sorteo verificable del plantel ({@link DesempateSorteado},
 *       decision P-19 de Pablo, 2026-12-02). Ni la fecha de ingreso ni el numero de cupo: el organizador entra primero
 *       y tiene el cupo 1, y con ese desempate cobraba siempre primero (REV-11 R11-01).
 *   <li>Empate entre quienes SI tienen historial y el mismo puntaje: la fecha de ingreso al grupo, la mas antigua
 *       primero, y despues el numero de cupo. P-19 no decide sobre este caso (ambiguedad A8 del plan, a confirmar con
 *       Pablo): queda como estaba. Nunca queda un empate abierto: el mismo plantel con las mismas calificaciones y el
 *       mismo sorteo da siempre el mismo orden.
 * </ol>
 *
 * <p>El organizador no tiene posicion especial (RN-18): se ordena por su calificacion como cualquiera. Atomo puro: sin
 * red ni base. Quien llama ya resolvio los hechos afuera (las calificaciones y el sorteo).
 */
public final class OrdenPorCalificacion {

    private OrdenPorCalificacion() {}

    /** Un cupo OCUPADO del grupo, con su titular y cuando entro. */
    public record Ocupante(UUID cupoId, int numero, UUID participanteId, UUID usuarioId, OffsetDateTime fechaIngreso) {
        public Ocupante {
            Objects.requireNonNull(cupoId, "cupoId");
            Objects.requireNonNull(participanteId, "participanteId");
            Objects.requireNonNull(usuarioId, "usuarioId");
            Objects.requireNonNull(fechaIngreso, "fechaIngreso");
        }
    }

    /**
     * La calificacion vigente de una persona segun {@code transparencia}. Sin historial: puntaje, version y fecha nulos
     * y sin factores.
     */
    public record Calificacion(
            UUID usuarioId,
            boolean tieneHistorial,
            BigDecimal puntaje,
            String modeloVersion,
            OffsetDateTime calculadoEn,
            List<Factor> factores) {
        public Calificacion {
            Objects.requireNonNull(usuarioId, "usuarioId");
            if (tieneHistorial && puntaje == null) {
                throw new IllegalArgumentException("una calificacion con historial trae su puntaje");
            }
            if (!tieneHistorial) {
                puntaje = null;
            }
            factores = factores == null ? List.of() : List.copyOf(factores);
        }

        public static Calificacion sinHistorial(UUID usuarioId) {
            return new Calificacion(usuarioId, false, null, null, null, List.of());
        }
    }

    /** Un factor del modelo y cuanto aporta al puntaje. */
    public record Factor(String codigo, BigDecimal contribucion) {}

    /** El turno que le toca a un ocupante ({@code orden} 1 cobra en el periodo 1) y la calificacion con que se decidio. */
    public record Asignado(int orden, Ocupante ocupante, Calificacion calificacion) {}

    /** Con historial, {@code sorteado} vale 0 y no desempata: decide la fecha de ingreso y despues el numero. */
    private static final Comparator<Asignable> ORDEN = Comparator.comparing(
                    (Asignable a) -> !a.calificacion().tieneHistorial())
            .thenComparing(
                    a -> a.calificacion().tieneHistorial() ? a.calificacion().puntaje() : BigDecimal.ZERO,
                    Comparator.reverseOrder())
            .thenComparingInt(Asignable::sorteado)
            .thenComparing(a -> a.ocupante().fechaIngreso())
            .thenComparingInt(a -> a.ocupante().numero());

    private record Asignable(Ocupante ocupante, Calificacion calificacion, int sorteado) {}

    /**
     * El orden de cobro del plantel.
     *
     * @param sorteo la permutacion de los cupos que dio el sorteo verificable ({@link DesempateSorteado#cuposEnOrden()})
     * @throws IllegalArgumentException si a algun ocupante le falta su calificacion: no se ordena con un hueco (quien
     *     llama falla limpio con su codigo de contrato)
     * @throws IllegalStateException si el sorteo falta o no tiene, exactamente una vez, a cada ocupante sin historial:
     *     sin sorteo no se vuelve a la fecha de ingreso (eso le daba el primer turno al organizador)
     */
    public static List<Asignado> ordenar(
            List<Ocupante> plantel, Map<UUID, Calificacion> calificaciones, List<UUID> sorteo) {
        List<Asignable> asignables = new ArrayList<>(plantel.size());
        for (Ocupante o : plantel) {
            Calificacion c = calificaciones.get(o.usuarioId());
            if (c == null) {
                throw new IllegalArgumentException("falta la calificacion de un ocupante del grupo");
            }
            int sorteado = 0;
            if (!c.tieneHistorial()) {
                if (sorteo == null
                        || sorteo.indexOf(o.cupoId()) < 0
                        || sorteo.indexOf(o.cupoId()) != sorteo.lastIndexOf(o.cupoId())) {
                    throw new IllegalStateException(
                            "el sorteo no tiene exactamente una vez a un ocupante sin historial");
                }
                sorteado = sorteo.indexOf(o.cupoId()) + 1;
            }
            asignables.add(new Asignable(o, c, sorteado));
        }
        asignables.sort(ORDEN);
        List<Asignado> salida = new ArrayList<>(asignables.size());
        for (int i = 0; i < asignables.size(); i++) {
            salida.add(new Asignado(
                    i + 1, asignables.get(i).ocupante(), asignables.get(i).calificacion()));
        }
        return List.copyOf(salida);
    }
}
