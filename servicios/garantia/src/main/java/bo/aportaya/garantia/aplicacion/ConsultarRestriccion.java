package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Si alguien esta en la lista de restriccion interna, y con que nivel.
 *
 * <p>La pregunta CU-68 antes de aceptar a alguien en un grupo. La lista es de este
 * servicio y {@code grupos} no la puede leer (invariante 11).
 *
 * <p>Devuelve tambien **cuanto tendria que pagar para salir**: una restriccion sin
 * salida es una condena, y el que consulta necesita poder decirle a la persona que
 * hacer, no solo que no puede entrar.
 */
@Service
public class ConsultarRestriccion {

    private final Datos datos;
    private final GestionRepositorio gestion;
    private final Reloj reloj;

    public ConsultarRestriccion(Datos datos, GestionRepositorio gestion, Reloj reloj) {
        this.datos = datos;
        this.gestion = gestion;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public Restriccion ejecutar(UUID usuarioId, ContextoSesion ctx) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> gestion.restriccionVigente(dsl, usuarioId, ahora)
                .map(r -> new Restriccion(true, r.nivel(), gestion.deudaViva(dsl, usuarioId)))
                .orElseGet(() -> new Restriccion(false, null, List.of())));
    }

    /**
     * La respuesta, armada a partir de la deuda viva agrupada por moneda (B-10).
     *
     * <p>{@code porMoneda} es la verdad: una suma por moneda. {@code moneda} y
     * {@code montoQueLaLevanta} se derivan de ella y solo dicen algo cuando hay una sola
     * moneda; con varias, los dos quedan vacios (R7-20): nunca se suman monedas distintas
     * (regla 91.1.2). {@code montoQueLaLevanta} se conserva por compatibilidad con
     * {@code grupos} (regla 98.1.3) y el contrato lo marca {@code deprecated}.
     */
    public record Restriccion(boolean vigente, String nivel, List<Dinero> porMoneda) {

        public Restriccion {
            porMoneda = List.copyOf(porMoneda);
        }

        /** La moneda de toda la deuda viva, si es una sola; vacio sin deuda o con varias monedas. */
        public Optional<Moneda> moneda() {
            return porMoneda.size() == 1 ? Optional.of(porMoneda.get(0).moneda()) : Optional.empty();
        }

        /**
         * La suma de los saldos si son todos de una sola moneda; cero sin deuda viva; {@code null}
         * con mas de una moneda (R7-20): ahi no hay un numero que decir y se lee {@link #porMoneda()}.
         */
        public BigDecimal montoQueLaLevanta() {
            if (porMoneda.size() > 1) {
                return null;
            }
            return porMoneda.isEmpty() ? BigDecimal.ZERO : porMoneda.get(0).monto();
        }
    }
}
