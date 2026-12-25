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
 * <p>{@code paraAlarmas} es la parte de las alarmas del sistema: una alarma que va y viene no deja sin avisos a las personas, y
 * un dia de muchos avisos no deja a nadie sin enterarse de una alarma.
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
    private final int paraAlarmas;
    private final int avisoPorCiento;
    private int enviados;
    private int alarmas;
    private Instant leidoEn = Instant.EPOCH;

    public CupoDeCorreo(
            Datos datos,
            PlatformTransactionManager transacciones,
            Reloj reloj,
            int tope,
            int reservado,
            int paraAlarmas,
            int avisoPorCiento) {
        if (tope < 1
                || reservado < 0
                || paraAlarmas < 1
                || reservado + paraAlarmas >= tope
                || avisoPorCiento < 1
                || avisoPorCiento > 100) {
            throw new IllegalStateException("aportaya.notificaciones.correo: tope-diario mayor que cero, reservado mas"
                    + " alarmas (al menos una) menor que el tope y aviso-por-ciento entre 1 y 100");
        }
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.transaccion.setReadOnly(true);
        this.reloj = reloj;
        this.tope = tope;
        this.reservado = reservado;
        this.paraAlarmas = paraAlarmas;
        this.avisoPorCiento = avisoPorCiento;
    }

    /** Lo de seguridad siempre se intenta: si de verdad no entra, lo dice Google. */
    public synchronized boolean hayLugar(PrioridadDelCorreo prioridad) {
        releer();
        return switch (prioridad) {
            case SEGURIDAD -> true;
            case ALARMA -> alarmas < paraAlarmas;
            default -> enviados - alarmas < tope - reservado - paraAlarmas;
        };
    }

    public synchronized void salioUno(PrioridadDelCorreo prioridad) {
        enviados++;
        if (prioridad == PrioridadDelCorreo.ALARMA) {
            alarmas++;
        }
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
        var salieron = transaccion.execute(t -> datos.conContexto(
                sistema(),
                dsl -> dsl.fetchSingle(
                        """
                        SELECT count(*)::int, count(*) FILTER (WHERE v.tipo = 'ALARMA_CRITICA_DEL_SISTEMA')::int
                          FROM notificaciones.envio_notificacion e
                          JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                          JOIN notificaciones.evento_notificable v ON v.id = n.evento_id
                         WHERE e.canal = 'CORREO' AND e.enviado_en > ?::timestamptz
                        """,
                        desde)));
        enviados = salieron.get(0, Integer.class);
        alarmas = salieron.get(1, Integer.class);
        leidoEn = ahora;
        if (enviados * 100L >= (long) tope * avisoPorCiento) {
            LOG.warn("Tope diario de envios: van {} de {} en 24 horas (avisa al {} %)", enviados, tope, avisoPorCiento);
        }
    }

    /** Se pregunta una vez, antes de mandar: despues de que el correo salio ya no puede fallar nada. */
    public PrioridadDelCorreo prioridadDe(UUID envioId) {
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
