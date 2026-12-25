package bo.aportaya.notificaciones.infraestructura.correo;

import bo.aportaya.notificaciones.dominio.PrioridadDelCorreo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Los correos que salieron en las ultimas 24 horas y si entra uno mas. Google cuenta una ventana que se corre, no el dia del
 * calendario, y corta el envio de TODA la casilla hasta 24 horas: por eso el tope se cuida aca, antes de llegar al suyo.
 *
 * <p>{@code reservado} es la parte que solo usa la seguridad de la cuenta. Los codigos de ingreso y las invitaciones los manda
 * {@code identidad} por la misma casilla y los cuenta ella: los dos topes sumados quedan por debajo del de Google.
 *
 * <p>El conteo se relee de la base cada {@link #VIGENCIA} y en el medio se suma lo propio: despacha una sola replica a la vez.
 */
public class CupoDeCorreo {

    /** El codigo con que un envio vuelve a la cola a esperar, sin gastar intento. */
    public static final String TOPE_DIARIO = "TOPE_DIARIO_DEL_CORREO";

    static final Duration VENTANA = Duration.ofHours(24);
    static final Duration VIGENCIA = Duration.ofMinutes(5);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a15");
    private static final Logger LOG = LoggerFactory.getLogger(CupoDeCorreo.class);

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final Reloj reloj;
    private final int tope;
    private final int reservado;
    private final int avisoPorCiento;
    private int enviados;
    private Instant leidoEn = Instant.EPOCH;

    public CupoDeCorreo(
            Datos datos,
            PlatformTransactionManager transacciones,
            Reloj reloj,
            int tope,
            int reservado,
            int avisoPorCiento) {
        if (tope < 1 || reservado < 0 || reservado >= tope || avisoPorCiento < 1 || avisoPorCiento > 100) {
            throw new IllegalStateException(
                    "aportaya.notificaciones.correo: tope-diario mayor que cero, reservado menor"
                            + " que el tope y aviso-por-ciento entre 1 y 100");
        }
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.transaccion.setReadOnly(true);
        this.reloj = reloj;
        this.tope = tope;
        this.reservado = reservado;
        this.avisoPorCiento = avisoPorCiento;
    }

    /** Lo de seguridad siempre se intenta: si de verdad no entra, lo dice Google. */
    public synchronized boolean hayLugar(UUID envioId) {
        releer();
        return prioridadDe(envioId) == PrioridadDelCorreo.SEGURIDAD || enviados < tope - reservado;
    }

    public synchronized void salioUno() {
        enviados++;
    }

    /** Para la metrica: los de las ultimas 24 horas. */
    public synchronized int enviados() {
        return enviados;
    }

    private void releer() {
        Instant ahora = reloj.ahora();
        if (leidoEn.plus(VIGENCIA).isAfter(ahora)) {
            return;
        }
        OffsetDateTime desde = ahora.minus(VENTANA).atOffset(ZoneOffset.UTC);
        enviados = transaccion.execute(t -> datos.conContexto(sistema(), dsl -> dsl.fetchSingle(
                        """
                        SELECT count(*)::int FROM notificaciones.envio_notificacion
                         WHERE canal = 'CORREO' AND enviado_en > ?::timestamptz
                        """,
                        desde)
                .get(0, Integer.class)));
        leidoEn = ahora;
        if (enviados * 100L >= (long) tope * avisoPorCiento) {
            LOG.warn("Tope diario de envios: van {} de {} en 24 horas (avisa al {} %)", enviados, tope, avisoPorCiento);
        }
    }

    private PrioridadDelCorreo prioridadDe(UUID envioId) {
        return transaccion.execute(t -> datos.conContexto(sistema(), dsl -> dsl.fetchOptional(
                        """
                        SELECT v.tipo, v.categoria, v.es_obligatorio
                          FROM notificaciones.envio_notificacion e
                          JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                          JOIN notificaciones.evento_notificable v ON v.id = n.evento_id
                         WHERE e.id = ?
                        """,
                        envioId)
                .map(f ->
                        PrioridadDelCorreo.de(f.get(0, String.class), f.get(1, String.class), f.get(2, Boolean.class)))
                .orElse(PrioridadDelCorreo.OBLIGATORIO)));
    }

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
    }
}
