package bo.aportaya.grupos.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * D7 (decisiones de Pablo, 2026-12-08): una solicitud de ingreso que el organizador no respondio en 48 horas escala al
 * backoffice. La solicitud sigue {@code PENDIENTE} (no pasa a {@code EXPIRADA}): lo que cambia es que gana su
 * {@code escalada_en} y aparece en {@code GET /grupos/solicitudes-escaladas}, donde un operador la resuelve igual que
 * cualquier otra (CU-68). No decide nada por nadie ni toca dinero.
 *
 * <p><b>Idempotente por precondicion en la escritura (96.3.2):</b> el {@code UPDATE} exige {@code estado = 'PENDIENTE'}
 * y {@code escalada_en IS NULL}. Una segunda vuelta, o dos replicas a la vez, no escalan dos veces ni mueven una fecha ya
 * escrita: la fecha del escalamiento es la de la primera vuelta que la vio vencida.
 */
@Service
public class EscalamientoDeSolicitudes {

    /** El proceso que escala: fijo y propio, para poder leerlo en el registro. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000000d7");

    private final Datos datos;
    private final Reloj reloj;
    private final int horas;

    public EscalamientoDeSolicitudes(
            Datos datos, Reloj reloj, @Value("${aportaya.grupos.solicitudes.escalamiento-horas:48}") int horas) {
        if (horas < 1) {
            throw new IllegalArgumentException("aportaya.grupos.solicitudes.escalamiento-horas debe ser >= 1");
        }
        this.datos = datos;
        this.reloj = reloj;
        this.horas = horas;
    }

    /** Escala las solicitudes pendientes con {@code horas} o mas sin respuesta. Devuelve las que escalo esta vuelta. */
    @Transactional(timeoutString = "${aportaya.grupos.trabajos.escalamiento-solicitudes.timeout-segundos:120}")
    public List<UUID> escalarLasVencidas(Traza traza) {
        return escalarHasta(reloj.ahora().atOffset(ZoneOffset.UTC), traza);
    }

    /** Variante con el instante explicito, para probar los bordes del plazo sin esperar. */
    @Transactional(timeoutString = "${aportaya.grupos.trabajos.escalamiento-solicitudes.timeout-segundos:120}")
    public List<UUID> escalarHasta(OffsetDateTime ahora, Traza traza) {
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, traza);
        OffsetDateTime limite = ahora.minusHours(horas);
        return datos.conContexto(ctx, dsl -> dsl.fetch(
                        """
                        UPDATE grupos.solicitud_ingreso
                           SET escalada_en = ?::timestamptz
                         WHERE estado = 'PENDIENTE'
                           AND escalada_en IS NULL
                           AND fecha_solicitud <= ?::timestamptz
                        RETURNING id
                        """,
                        ahora,
                        limite)
                .getValues("id", UUID.class));
    }
}
