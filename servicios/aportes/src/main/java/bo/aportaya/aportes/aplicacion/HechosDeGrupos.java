package bo.aportaya.aportes.aplicacion;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Lo que `aportes` necesita saber de `grupos` antes de registrar un pago (B15/B5): de quien es la
 * obligacion y si el periodo sigue abierto. Se pregunta por su contrato; este servicio no lee el
 * esquema de grupos (invariante 11).
 */
public interface HechosDeGrupos {

    /** {@code empty} si grupos no contesto: quien pregunta decide que significa (para dinero, rechazar). */
    Optional<Admisibilidad> admisibilidad(UUID participanteId, UUID periodoId);

    /**
     * {@code rotulo}: el nombre del grupo y el numero del periodo (B-58, campos opcionales del contrato 1.1.0 de grupos),
     * para el aviso del cobro. Vacio si grupos no los mando (version anterior, o no es del titular).
     *
     * <p>{@code participaDesde}: cuando entro al grupo de esa cuota. Vacio si grupos no lo mando: solo importa en la espera que
     * sigue a recuperar la clave, y ahi no saberlo es rechazar.
     */
    record Admisibilidad(
            boolean esDelUsuario, boolean periodoAbierto, Optional<Rotulo> rotulo, Optional<Instant> participaDesde) {

        /** Sin rotulo: lo que contesta un grupos anterior a 1.1.0 (y los dobles de las pruebas que no lo necesitan). */
        public Admisibilidad(boolean esDelUsuario, boolean periodoAbierto) {
            this(esDelUsuario, periodoAbierto, Optional.empty(), Optional.empty());
        }
    }

    /** Como se llama el grupo y que numero de periodo es: lo que el aviso del cobro le muestra a la persona. */
    record Rotulo(String grupoNombre, int periodoNumero) {}
}
