package bo.aportaya.identidad.infraestructura;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import io.micrometer.core.instrument.MeterRegistry;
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
 *
 * <p>De cada total hay una parte reservada para el codigo de ingreso de quien no tiene otro canal: el alta no la puede
 * gastar, y sus topes por red y por numero se cuentan solo sobre codigos de ingreso, que salen recien con la clave buena.
 */
@Component
public class LimitesDelCodigoDeCelular {

    static final CodigoError HAY_QUE_ESPERAR = CodigoError.de(1, 25);
    /** Prefijo de la clave de idempotencia de un codigo de ingreso. */
    static final String DE_INGRESO = "ingreso:";
    /** Lo mira la alarma ALR-88: un codigo que no salio, o no se comprobo, porque el total ya estaba gastado. */
    static final String METRICA_TOPES_AGOTADOS = "aportaya.identidad.whatsapp.topes_agotados";

    private final int porRedPorHora;
    private final int porRedPorDia;
    private final int totalPorHora;
    private final int totalPorDia;
    private final int confirmacionesPorRed;
    private final int confirmacionesPorNumero;
    private final int confirmacionesEnTotal;
    private final int reservaPorHora;
    private final int reservaPorDia;
    private final int reservaDeConfirmaciones;
    private final MeterRegistry metricas;

    public LimitesDelCodigoDeCelular(
            @Value("${aportaya.identidad.whatsapp.por-red-por-hora:5}") int porRedPorHora,
            @Value("${aportaya.identidad.whatsapp.por-red-por-dia:20}") int porRedPorDia,
            @Value("${aportaya.identidad.whatsapp.total-por-hora:28}") int totalPorHora,
            @Value("${aportaya.identidad.whatsapp.total-por-dia:140}") int totalPorDia,
            @Value("${aportaya.identidad.whatsapp.confirmaciones-por-red:15}") int confirmacionesPorRed,
            @Value("${aportaya.identidad.whatsapp.confirmaciones-por-numero:15}") int confirmacionesPorNumero,
            @Value("${aportaya.identidad.whatsapp.confirmaciones-en-total:50}") int confirmacionesEnTotal,
            @Value("${aportaya.identidad.whatsapp.reserva-ingreso-por-hora:8}") int reservaPorHora,
            @Value("${aportaya.identidad.whatsapp.reserva-ingreso-por-dia:30}") int reservaPorDia,
            @Value("${aportaya.identidad.whatsapp.reserva-ingreso-confirmaciones:15}") int reservaDeConfirmaciones,
            MeterRegistry metricas) {
        // La pasarela admite 60 comprobaciones por cuarto de hora y para ella todo identidad es una sola direccion.
        int confirmacionesDelAlta = confirmacionesEnTotal - reservaDeConfirmaciones;
        if (confirmacionesEnTotal >= 60
                || reservaPorHora < 1
                || reservaPorDia < 1
                || reservaDeConfirmaciones < 1
                || confirmacionesPorRed >= confirmacionesDelAlta
                || confirmacionesPorNumero >= confirmacionesDelAlta
                || porRedPorHora >= totalPorHora - reservaPorHora
                || porRedPorDia >= totalPorDia - reservaPorDia) {
            throw new IllegalStateException("aportaya.identidad.whatsapp: ninguna parte puede gastar el total");
        }
        this.porRedPorHora = porRedPorHora;
        this.porRedPorDia = porRedPorDia;
        this.totalPorHora = totalPorHora;
        this.totalPorDia = totalPorDia;
        this.confirmacionesPorRed = confirmacionesPorRed;
        this.confirmacionesPorNumero = confirmacionesPorNumero;
        this.confirmacionesEnTotal = confirmacionesEnTotal;
        this.reservaPorHora = reservaPorHora;
        this.reservaPorDia = reservaPorDia;
        this.reservaDeConfirmaciones = reservaDeConfirmaciones;
        this.metricas = metricas;
    }

    private void contarAgotado(boolean deIngreso) {
        metricas.counter(METRICA_TOPES_AGOTADOS, "parte", deIngreso ? "ingreso" : "alta")
                .increment();
    }

    /**
     * Antes de cada comprobacion, con su turno tomado. Se cuentan las de los codigos vivos en el ultimo cuarto de hora, que es
     * la ventana de la pasarela: las falladas y las acertadas. La red es la que pidio el codigo, la unica que conoce su id.
     */
    void verificarConfirmacion(DSLContext dsl, UUID id, OffsetDateTime ahora, boolean deIngreso) {
        var proposito = VerificacionCelularRepositorio.PROPOSITO;
        Record fila = dsl.fetchOne(
                """
                        SELECT firma_hmac, host(ip_origen) AS ip FROM identidad.token_verificacion\
                         WHERE proposito = ? AND canal_entrega = 'WHATSAPP' AND id = ?""",
                proposito,
                id);
        if (fila == null) {
            return;
        }
        String ip = fila.get("ip", String.class);
        // La misma red: la direccion y, en IPv6, su /64, que es lo que le toca a un solo abonado.
        Record hechas = dsl.fetchSingle(
                """
                        SELECT coalesce(sum(n), 0) AS total, coalesce(sum(n) FILTER (WHERE NOT de_ingreso), 0) AS alta,\
                         coalesce(sum(n) FILTER (WHERE firma_hmac = ? AND (de_ingreso OR NOT ?::boolean)), 0) AS numero,\
                         coalesce(sum(n) FILTER (WHERE (de_ingreso OR NOT ?::boolean) AND (ip_origen = ?::inet\
                         OR (family(?::inet) = 6 AND ip_origen <<= network(set_masklen(?::inet, 64))))), 0) AS red\
                         FROM (SELECT intentos_fallidos + (estado = 'CONSUMIDO')::int AS n, firma_hmac, ip_origen,\
                         starts_with(clave_idempotencia, ?) AS de_ingreso\
                         FROM identidad.token_verificacion WHERE proposito = ? AND canal_entrega = 'WHATSAPP'\
                         AND expira_en > ?::timestamptz) vivos""",
                fila.get("firma_hmac", String.class),
                deIngreso,
                deIngreso,
                ip,
                ip,
                ip,
                DE_INGRESO,
                proposito,
                ahora.minusMinutes(15));
        boolean agotado = hechas.get("total", Long.class) >= confirmacionesEnTotal
                || (!deIngreso && hechas.get("alta", Long.class) >= confirmacionesEnTotal - reservaDeConfirmaciones);
        if (agotado) {
            contarAgotado(deIngreso);
        }
        if (agotado
                || hechas.get("numero", Long.class) >= confirmacionesPorNumero
                || hechas.get("red", Long.class) >= confirmacionesPorRed) {
            throw espera(Duration.ofMinutes(15), "Hubo demasiados intentos. Proba mas tarde o usa tu correo.");
        }
    }

    /** Dentro de la transaccion que emite, con el turno ya tomado: si pasa, la fila que sigue cuenta. */
    void verificar(DSLContext dsl, String huella, String ip, OffsetDateTime ahora, Record pol, boolean deIngreso) {
        OffsetDateTime ultima = (OffsetDateTime) dsl.fetchValue(
                """
                        SELECT max(emitido_en) FROM identidad.token_verificacion WHERE proposito = ? AND firma_hmac = ?\
                         AND (starts_with(clave_idempotencia, ?) OR NOT ?::boolean)""",
                VerificacionCelularRepositorio.PROPOSITO,
                huella,
                DE_INGRESO,
                deIngreso);
        if (ultima != null) {
            var desde = ultima.plusSeconds(pol.get("cooldown_reenvio_segundos", Integer.class));
            if (desde.isAfter(ahora)) {
                throw espera(Duration.between(ahora, desde), "Espera un momento antes de pedir otro codigo.");
            }
        }
        if (delNumero(dsl, huella, ahora.minusDays(1), deIngreso) >= pol.get("max_emisiones_por_dia", Short.class)) {
            throw espera(Duration.ofDays(1), "Alcanzaste el limite diario de codigos para este numero.");
        }
        if (delNumero(dsl, huella, ahora.minusHours(1), deIngreso)
                >= pol.get("max_reenvios_por_hora", Short.class) + 1) {
            throw espera(Duration.ofHours(1), "Alcanzaste el limite de codigos por hora para este numero.");
        }
        Record salidos = dsl.fetchSingle(
                """
                        SELECT count(*) FILTER (WHERE misma_red AND emitido_en >= ?::timestamptz) AS red_hora,\
                         count(*) FILTER (WHERE misma_red) AS red_dia,\
                         count(*) FILTER (WHERE emitido_en >= ?::timestamptz) AS hora, count(*) AS dia,\
                         count(*) FILTER (WHERE NOT de_ingreso AND emitido_en >= ?::timestamptz) AS alta_hora,\
                         count(*) FILTER (WHERE NOT de_ingreso) AS alta_dia\
                         FROM (SELECT emitido_en, starts_with(clave_idempotencia, ?) AS de_ingreso,\
                         (ip_origen = ?::inet OR (family(?::inet) = 6 AND ip_origen <<= network(set_masklen(?::inet, 64))))\
                         AND (starts_with(clave_idempotencia, ?) OR NOT ?::boolean) AS misma_red\
                         FROM identidad.token_verificacion WHERE proposito = ? AND canal_entrega = 'WHATSAPP'\
                         AND emitido_en >= ?::timestamptz) enviados""",
                ahora.minusHours(1),
                ahora.minusHours(1),
                ahora.minusHours(1),
                DE_INGRESO,
                ip,
                ip,
                ip,
                DE_INGRESO,
                deIngreso,
                VerificacionCelularRepositorio.PROPOSITO,
                ahora.minusDays(1));
        if (salidos.get("red_hora", Long.class) >= porRedPorHora) {
            throw espera(Duration.ofHours(1), "Desde esta conexion ya se pidieron muchos codigos. Proba mas tarde.");
        }
        if (salidos.get("red_dia", Long.class) >= porRedPorDia) {
            throw espera(Duration.ofDays(1), "Desde esta conexion ya se pidieron muchos codigos. Usa tu correo.");
        }
        // Agotado el total el canal no esta disponible: la app ofrece el correo.
        if (salidos.get("hora", Long.class) >= totalPorHora
                || salidos.get("dia", Long.class) >= totalPorDia
                || (!deIngreso
                        && (salidos.get("alta_hora", Long.class) >= totalPorHora - reservaPorHora
                                || salidos.get("alta_dia", Long.class) >= totalPorDia - reservaPorDia))) {
            contarAgotado(deIngreso);
            throw new ErrorDeNegocio(
                    CodigoError.de(1, 23), "Ahora no podemos mandar codigos por WhatsApp. Usa tu correo.");
        }
    }

    private static long delNumero(DSLContext dsl, String huella, OffsetDateTime desde, boolean deIngreso) {
        return contar(
                dsl,
                """
                        SELECT count(*) FROM identidad.token_verificacion WHERE proposito = ? AND firma_hmac = ?\
                         AND emitido_en >= ?::timestamptz AND (starts_with(clave_idempotencia, ?) OR NOT ?::boolean)""",
                VerificacionCelularRepositorio.PROPOSITO,
                huella,
                desde,
                DE_INGRESO,
                deIngreso);
    }

    private static long contar(DSLContext dsl, String sql, Object... valores) {
        return ((Number) dsl.fetchValue(sql, valores)).longValue();
    }

    private static ErrorDeNegocio espera(Duration cuanto, String mensaje) {
        return new ErrorDeNegocio(HAY_QUE_ESPERAR, mensaje, Map.of("segundos", Math.max(1, cuanto.toSeconds())));
    }
}
