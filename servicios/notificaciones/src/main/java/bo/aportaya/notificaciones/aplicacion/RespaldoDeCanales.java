package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio.EnCola;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.ZoneOffset;
import java.util.Optional;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * R12-15 (REV-12) · la cadena de respaldo ({@code cadena_respaldo}, p. ej. {@code PUSH>CORREO}) se resuelve con lo que
 * pasa en la ENTREGA, no al encolar. CU-80 encola el primer canal externo viable y deja los siguientes en
 * {@code CREADA}; CU-83 llama aca, en la transaccion que marca el envio:
 * <ul>
 *   <li>el externo SALIO → los respaldos en espera pasan a {@code SUPRIMIDA} «Respaldo no necesario»;
 *   <li>el externo fue a la COLA MUERTA → su notificacion queda {@code FALLIDA} SIEMPRE (R12-21a: tambien sin
 *       respaldo; antes quedaba {@code EN_COLA} para siempre) y, si hay respaldos en espera, CU-80 confirma el
 *       siguiente de la cadena (con sus puertas evaluadas ahora); si ese tampoco puede, el que sigue.
 * </ul>
 * R12-21b: lo que se emite al resolver el respaldo lleva el {@code correlation_id} del HECHO (el de la notificacion, que
 * es el del cobro), no la traza del lote de CU-83 que lo resolvio (regla 98.5.1).
 * El hecho se halla por la clave de deduplicacion ({@code <hecho>:<CANAL>}, como la arma {@code AvisosDelCiclo}). Un
 * envio cuya clave no termina en su canal, o de la bandeja, no tiene hecho: no se toca nada.
 *
 * <p>Un fallo aca NO tumba la marca del envio (eso devolveria a la cola un envio ya resuelto, R9-02): va en un punto de
 * guardado y, si falla, se registra (solo identificadores) y el respaldo queda en {@code CREADA}, visible.
 */
@Component
public class RespaldoDeCanales implements CU83DespacharLote.RespaldoAlResolver {

    private static final Logger LOG = LoggerFactory.getLogger(RespaldoDeCanales.class);

    private final NotificacionRepositorio notificaciones;
    private final CU80DespacharNotificacion cu80;
    private final Reloj reloj;

    public RespaldoDeCanales(NotificacionRepositorio notificaciones, CU80DespacharNotificacion cu80, Reloj reloj) {
        this.notificaciones = notificaciones;
        this.cu80 = cu80;
        this.reloj = reloj;
    }

    @Override
    public void entregado(DSLContext dsl, EnCola envio, ContextoSesion ctx) {
        enPuntoDeGuardado(dsl, envio, "entregado", () -> hechoDe(dsl, envio)
                .ifPresent(h ->
                        cu80.suprimirRespaldosEn(dsl, h.prefijo(), envio.canal().name(), h.contexto(ctx))));
    }

    @Override
    public void fallido(DSLContext dsl, EnCola envio, ContextoSesion ctx) {
        enPuntoDeGuardado(dsl, envio, "fallido", () -> hechoDe(dsl, envio).ifPresent(h -> {
            notificaciones.cambiarEstado(
                    dsl, h.notificacionId(), "FALLIDA", reloj.ahora().atOffset(ZoneOffset.UTC));
            if (!notificaciones.pendientesDe(dsl, h.prefijo()).isEmpty()) {
                cu80.confirmarEn(dsl, h.prefijo(), h.contexto(ctx));
            }
        }));
    }

    private Optional<Hecho> hechoDe(DSLContext dsl, EnCola envio) {
        if (envio.canal() == Canal.IN_APP) {
            return Optional.empty();
        }
        String sufijo = ":" + envio.canal().name();
        return notificaciones
                .deEnvio(dsl, envio.envioId())
                .filter(n -> n.clave().endsWith(sufijo))
                .map(n -> new Hecho(
                        n.notificacionId(),
                        n.correlationId(),
                        n.clave()
                                .substring(
                                        0,
                                        n.clave().length()
                                                - envio.canal().name().length())));
    }

    private static void enPuntoDeGuardado(DSLContext dsl, EnCola envio, String que, Runnable paso) {
        dsl.execute("SAVEPOINT respaldo_de_canales");
        try {
            paso.run();
            dsl.execute("RELEASE SAVEPOINT respaldo_de_canales");
        } catch (RuntimeException fallo) {
            dsl.execute("ROLLBACK TO SAVEPOINT respaldo_de_canales");
            LOG.warn("CU-83: no se pudo resolver el respaldo del envio {} ({})", envio.envioId(), que, fallo);
        }
    }

    private record Hecho(java.util.UUID notificacionId, java.util.UUID correlationId, String prefijo) {
        /** El mismo actor del lote, con la traza del hecho (si la fila no la tiene, la del lote). */
        ContextoSesion contexto(ContextoSesion delLote) {
            return correlationId == null
                    ? delLote
                    : new ContextoSesion(
                            delLote.usuarioId(),
                            delLote.rol(),
                            new Traza(correlationId.toString()),
                            delLote.dispositivo());
        }
    }
}
