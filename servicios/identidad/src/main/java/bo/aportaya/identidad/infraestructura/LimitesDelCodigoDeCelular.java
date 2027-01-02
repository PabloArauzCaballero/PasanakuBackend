package bo.aportaya.identidad.infraestructura;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cuantos codigos por WhatsApp salen: por numero (politica_token), por red y entre todos. Se cuentan en nuestra base y
 * no dependen de la pasarela, que los pierde al reiniciarse y ve a todo identidad como una sola direccion.
 */
@Component
public class LimitesDelCodigoDeCelular {

    static final CodigoError HAY_QUE_ESPERAR = CodigoError.de(1, 25);

    private final int porRedPorHora;
    private final int totalPorCuartoDeHora;

    public LimitesDelCodigoDeCelular(
            @Value("${aportaya.identidad.whatsapp.por-red-por-hora:10}") int porRedPorHora,
            @Value("${aportaya.identidad.whatsapp.total-por-cuarto-de-hora:30}") int totalPorCuartoDeHora) {
        this.porRedPorHora = porRedPorHora;
        this.totalPorCuartoDeHora = totalPorCuartoDeHora;
    }

    /** Dentro de la transaccion que emite, con el turno ya tomado: si pasa, la fila que sigue cuenta. */
    void verificar(DSLContext dsl, String huella, String ip, OffsetDateTime ahora, Record pol) {
        OffsetDateTime ultima = (OffsetDateTime) dsl.fetchValue(
                "SELECT max(emitido_en) FROM identidad.token_verificacion WHERE proposito = ? AND firma_hmac = ?",
                VerificacionCelularRepositorio.PROPOSITO,
                huella);
        if (ultima != null) {
            var desde = ultima.plusSeconds(pol.get("cooldown_reenvio_segundos", Integer.class));
            if (desde.isAfter(ahora)) {
                throw espera(Duration.between(ahora, desde), "Espera un momento antes de pedir otro codigo.");
            }
        }
        if (delNumero(dsl, huella, ahora.minusDays(1)) >= pol.get("max_emisiones_por_dia", Short.class)) {
            throw espera(Duration.ofDays(1), "Alcanzaste el limite diario de codigos para este numero.");
        }
        if (delNumero(dsl, huella, ahora.minusHours(1)) >= pol.get("max_reenvios_por_hora", Short.class) + 1) {
            throw espera(Duration.ofHours(1), "Alcanzaste el limite de codigos por hora para este numero.");
        }
        long deLaRed = contar(
                dsl,
                """
                        SELECT count(*) FROM identidad.token_verificacion WHERE proposito = ? AND canal_entrega = 'WHATSAPP'\
                         AND ip_origen = ?::inet AND emitido_en >= ?::timestamptz""",
                VerificacionCelularRepositorio.PROPOSITO,
                ip,
                ahora.minusHours(1));
        if (deLaRed >= porRedPorHora) {
            throw espera(Duration.ofHours(1), "Desde esta conexion ya se pidieron muchos codigos. Proba mas tarde.");
        }
        long deTodos = contar(
                dsl,
                """
                        SELECT count(*) FROM identidad.token_verificacion WHERE proposito = ? AND canal_entrega = 'WHATSAPP'\
                         AND emitido_en >= ?::timestamptz""",
                VerificacionCelularRepositorio.PROPOSITO,
                ahora.minusMinutes(15));
        if (deTodos >= totalPorCuartoDeHora) {
            throw espera(Duration.ofMinutes(15), "Ahora no podemos mandar mas codigos por WhatsApp. Usa tu correo.");
        }
    }

    private static long delNumero(DSLContext dsl, String huella, OffsetDateTime desde) {
        return contar(
                dsl,
                """
                        SELECT count(*) FROM identidad.token_verificacion WHERE proposito = ? AND firma_hmac = ?\
                         AND emitido_en >= ?::timestamptz""",
                VerificacionCelularRepositorio.PROPOSITO,
                huella,
                desde);
    }

    private static long contar(DSLContext dsl, String sql, Object... valores) {
        return ((Number) dsl.fetchValue(sql, valores)).longValue();
    }

    private static ErrorDeNegocio espera(Duration cuanto, String mensaje) {
        return new ErrorDeNegocio(HAY_QUE_ESPERAR, mensaje, Map.of("segundos", Math.max(1, cuanto.toSeconds())));
    }
}
