package bo.aportaya.identidad.infraestructura;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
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

    /** La misma red: la direccion y, en IPv6, su /64, que es lo que le toca a un solo abonado. */
    private static final String DE_LA_RED =
            " AND (ip_origen = ?::inet OR (family(?::inet) = 6 AND ip_origen <<= network(set_masklen(?::inet, 64))))";

    private static final String DE_WHATSAPP =
            " FROM identidad.token_verificacion WHERE proposito = ? AND canal_entrega = 'WHATSAPP'";

    private final int porRedPorHora;
    private final int porRedPorDia;
    private final int totalPorCuartoDeHora;
    private final int totalPorDia;
    private final int confirmacionesPorRed;
    private final int confirmacionesPorNumero;
    private final int confirmacionesEnTotal;

    public LimitesDelCodigoDeCelular(
            @Value("${aportaya.identidad.whatsapp.por-red-por-hora:5}") int porRedPorHora,
            @Value("${aportaya.identidad.whatsapp.por-red-por-dia:20}") int porRedPorDia,
            @Value("${aportaya.identidad.whatsapp.total-por-cuarto-de-hora:30}") int totalPorCuartoDeHora,
            @Value("${aportaya.identidad.whatsapp.total-por-dia:200}") int totalPorDia,
            @Value("${aportaya.identidad.whatsapp.confirmaciones-por-red:15}") int confirmacionesPorRed,
            @Value("${aportaya.identidad.whatsapp.confirmaciones-por-numero:15}") int confirmacionesPorNumero,
            @Value("${aportaya.identidad.whatsapp.confirmaciones-en-total:50}") int confirmacionesEnTotal) {
        // La pasarela admite 60 comprobaciones por cuarto de hora y para ella todo identidad es una sola direccion.
        if (confirmacionesEnTotal >= 60
                || confirmacionesPorRed >= confirmacionesEnTotal
                || confirmacionesPorNumero >= confirmacionesEnTotal
                || porRedPorHora >= totalPorCuartoDeHora
                || porRedPorDia >= totalPorDia) {
            throw new IllegalStateException("aportaya.identidad.whatsapp: ninguna parte puede gastar el total");
        }
        this.porRedPorHora = porRedPorHora;
        this.porRedPorDia = porRedPorDia;
        this.totalPorCuartoDeHora = totalPorCuartoDeHora;
        this.totalPorDia = totalPorDia;
        this.confirmacionesPorRed = confirmacionesPorRed;
        this.confirmacionesPorNumero = confirmacionesPorNumero;
        this.confirmacionesEnTotal = confirmacionesEnTotal;
    }

    /**
     * Antes de cada comprobacion, con su turno tomado. Se cuentan las de los codigos vivos en el ultimo cuarto de hora, que es
     * la ventana de la pasarela: las falladas y las acertadas. La red es la que pidio el codigo, la unica que conoce su id.
     */
    void verificarConfirmacion(DSLContext dsl, UUID id, OffsetDateTime ahora) {
        Record fila = dsl.fetchOne(
                "SELECT firma_hmac, host(ip_origen) AS ip" + DE_WHATSAPP + " AND id = ?",
                VerificacionCelularRepositorio.PROPOSITO,
                id);
        if (fila == null) {
            return;
        }
        String suma = "SELECT coalesce(sum(intentos_fallidos + (estado = 'CONSUMIDO')::int), 0)" + DE_WHATSAPP
                + " AND expira_en > ?::timestamptz";
        var desde = ahora.minusMinutes(15);
        String ip = fila.get("ip", String.class);
        var proposito = VerificacionCelularRepositorio.PROPOSITO;
        boolean agotadas = contar(dsl, suma, proposito, desde) >= confirmacionesEnTotal
                || contar(dsl, suma + " AND firma_hmac = ?", proposito, desde, fila.get("firma_hmac", String.class))
                        >= confirmacionesPorNumero
                || contar(dsl, suma + DE_LA_RED, proposito, desde, ip, ip, ip) >= confirmacionesPorRed;
        if (agotadas) {
            throw espera(Duration.ofMinutes(15), "Hubo demasiados intentos. Proba mas tarde o usa tu correo.");
        }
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
        var proposito = VerificacionCelularRepositorio.PROPOSITO;
        String emitidos = "SELECT count(*)" + DE_WHATSAPP + " AND emitido_en >= ?::timestamptz";
        var hora = ahora.minusHours(1);
        var dia = ahora.minusDays(1);
        if (contar(dsl, emitidos + DE_LA_RED, proposito, hora, ip, ip, ip) >= porRedPorHora) {
            throw espera(Duration.ofHours(1), "Desde esta conexion ya se pidieron muchos codigos. Proba mas tarde.");
        }
        if (contar(dsl, emitidos + DE_LA_RED, proposito, dia, ip, ip, ip) >= porRedPorDia) {
            throw espera(Duration.ofDays(1), "Desde esta conexion ya se pidieron muchos codigos. Usa tu correo.");
        }
        // Agotado el total el canal no esta disponible para nadie: la app ofrece el correo.
        if (contar(dsl, emitidos, proposito, ahora.minusMinutes(15)) >= totalPorCuartoDeHora
                || contar(dsl, emitidos, proposito, dia) >= totalPorDia) {
            throw new ErrorDeNegocio(
                    CodigoError.de(1, 23), "Ahora no podemos mandar codigos por WhatsApp. Usa tu correo.");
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
