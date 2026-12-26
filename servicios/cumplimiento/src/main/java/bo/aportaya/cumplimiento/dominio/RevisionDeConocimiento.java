package bo.aportaya.cumplimiento.dominio;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/**
 * CU-06 · una revision de conocimiento por hacer (R-UIF-25). Sin nombre ni documento: quien la hace los ve en la ficha.
 *
 * @param venceEl el ultimo dia para hacerla, en Bolivia: el mismo que muestra la pantalla de plazos
 * @param pendiente ya vencio o esta por vencer
 */
public record RevisionDeConocimiento(
        UUID calificacionId,
        UUID usuarioId,
        String nivelDeRiesgo,
        int cadaCuantosMeses,
        LocalDate venceEl,
        boolean pendiente,
        Optional<Hecha> anterior) {

    /** Lo que declara quien la hizo. Ninguno de los dos cambia el riesgo, la cuenta ni un expediente. */
    public enum Resultado {
        /** Sin cambios. */
        RATIFICADA,
        /** Hace falta algo mas: se pide por su propio camino, donde decide otra persona. */
        OBSERVADA
    }

    public record Hecha(
            UUID id, String resultado, UUID ejecutadaPor, LocalDate fecha, String fundamento, String respaldo) {

        /** El mismo pedido de la misma persona, que se repitio porque no le llego la respuesta. */
        public boolean esElMismoPedido(
                UUID persona, Resultado resultado, String fundamento, String respaldo, LocalDate hoy) {
            return persona.equals(ejecutadaPor)
                    && resultado.name().equals(this.resultado)
                    && fundamento.equals(this.fundamento)
                    && respaldo.equals(this.respaldo)
                    && !fecha.isBefore(hoy.minusDays(1));
        }
    }
}
