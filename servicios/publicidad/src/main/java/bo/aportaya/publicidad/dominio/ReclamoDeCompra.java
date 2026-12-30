package bo.aportaya.publicidad.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * CU-162 · el reclamo de entrega tal como lo ve quien compro: en que esta, hasta cuando puede contar su version y como
 * termino. Sin el texto del negocio ni quien lo abrio (respuesta minima, regla 90.1.8).
 */
public record ReclamoDeCompra(
        UUID reclamoId,
        OffsetDateTime abiertoEn,
        OffsetDateTime venceEn,
        String estado,
        Optional<String> resultado,
        Optional<OffsetDateTime> miRespuestaEn) {

    public static final String ABIERTO = "ABIERTO";
    public static final String EN_REVISION = "EN_REVISION";
    public static final String RESUELTO = "RESUELTO";

    /** Decidido (aunque la plata todavia no se haya movido) o terminado con el codigo: ya no espera respuesta. */
    public static ReclamoDeCompra de(
            UUID reclamoId,
            OffsetDateTime abiertoEn,
            OffsetDateTime venceEn,
            Optional<String> decision,
            Optional<OffsetDateTime> terminadoEn,
            Optional<OffsetDateTime> respondidoEn) {
        Optional<String> resultado = decision.map(
                        d -> "NEGOCIO".equals(d) ? "A_FAVOR_DEL_NEGOCIO" : "A_FAVOR_DEL_CLIENTE")
                .or(() -> terminadoEn.map(t -> "ENTREGADA_CON_CODIGO"));
        String estado = resultado.isPresent() ? RESUELTO : respondidoEn.isPresent() ? EN_REVISION : ABIERTO;
        return new ReclamoDeCompra(reclamoId, abiertoEn, venceEn, estado, resultado, respondidoEn);
    }
}
