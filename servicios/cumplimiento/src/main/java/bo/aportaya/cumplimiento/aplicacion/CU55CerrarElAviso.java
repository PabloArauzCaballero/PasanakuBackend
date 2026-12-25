package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.ConteoDeAvisos;
import bo.aportaya.cumplimiento.infraestructura.AfectadosRepositorio;
import bo.aportaya.cumplimiento.infraestructura.CierreDelAvisoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.IncidenteSeguridadRepositorio;
import bo.aportaya.cumplimiento.infraestructura.IncidenteSeguridadRepositorio.Estado;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-55 · cuando el incidente queda notificado (R-SEG-21).
 *
 * <p>Solo, si les llego a todos, no hay listas sin confirmar y son tantos como se declararon. Si no, lo pide una persona con
 * motivo escrito y lo confirma <b>otra</b> sobre los mismos numeros. Si despues aparece alguien sin aviso, se reabre.
 */
@Service
public class CU55CerrarElAviso {

    private static final int MOTIVO_MINIMO = 10;

    private final Datos datos;
    private final IncidenteSeguridadRepositorio incidentes;
    private final AfectadosRepositorio afectados;
    private final CierreDelAvisoRepositorio cierres;
    private final Outbox outbox;
    private final Reloj reloj;
    private final Duration espera;

    public CU55CerrarElAviso(
            Datos datos,
            IncidenteSeguridadRepositorio incidentes,
            AfectadosRepositorio afectados,
            CierreDelAvisoRepositorio cierres,
            Outbox outbox,
            Reloj reloj,
            @Value("${cumplimiento.incidentes.espera-del-aviso}") Duration espera) {
        this.datos = datos;
        this.incidentes = incidentes;
        this.afectados = afectados;
        this.cierres = cierres;
        this.outbox = outbox;
        this.reloj = reloj;
        this.espera = espera;
    }

    /** La operacion anterior a los pedidos: marca lo que ya esta completo y no saltea a la segunda persona. */
    @Transactional
    public void cerrar(UUID incidenteId, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            var incidente = conDatosPersonales(dsl, incidenteId);
            if (incidente.notificadoEn().isEmpty() && !siLeLlegoATodos(dsl, incidente, ctx)) {
                throw sinEntregas();
            }
            return null;
        });
    }

    @Transactional
    public UUID pedir(UUID incidenteId, String motivo, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var incidente = conDatosPersonales(dsl, incidenteId);
            String limpio = motivo.strip();
            if (limpio.length() < MOTIVO_MINIMO) {
                throw invalido("El motivo es muy corto.");
            }
            ConteoDeAvisos conteo = contar(dsl, incidente);
            if (incidente.notificadoEn().isPresent() || !conteo.sePuedePedirElCierre()) {
                throw sinEntregas();
            }
            if (cierres.ultimo(dsl, incidenteId, "PEDIDO").isPresent()) {
                throw invalido("Ya hay un pedido de cierre esperando a otra persona.");
            }
            UUID id = cierres.pedir(dsl, incidenteId, conteo, limpio, ctx.usuarioId(), ahora());
            cierres.anotar(dsl, incidenteId, "CIERRE_PEDIDO", conteo, limpio, Map.of(), ctx, ahora());
            return id;
        });
    }

    @Transactional
    public void resolver(UUID incidenteId, UUID cierreId, boolean confirma, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            var incidente = conDatosPersonales(dsl, incidenteId);
            var pedido = cierres.ultimo(dsl, incidenteId, "PEDIDO")
                    .filter(c -> c.id().equals(cierreId))
                    .orElseThrow(() -> invalido("Ese pedido ya se resolvio o no es de este incidente."));
            if (confirma
                    && (pedido.pedidoPor().equals(ctx.usuarioId())
                            || afectados.avisoAMano(dsl, incidenteId, ctx.usuarioId()))) {
                throw new ErrorDeNegocio(
                        CodigoError.de(55, 7),
                        "Quien pide el cierre, o registro un aviso por otro medio, no lo puede confirmar.");
            }
            ConteoDeAvisos conteo = contar(dsl, incidente);
            if (confirma && !pedido.siguenIgual(conteo)) {
                throw invalido("Los numeros cambiaron desde que se pidio: hay que descartarlo y pedirlo de nuevo.");
            }
            cierres.resolver(dsl, cierreId, confirma ? "CONFIRMADO" : "DESCARTADO", ctx.usuarioId(), ahora());
            cierres.anotar(
                    dsl,
                    incidenteId,
                    confirma ? "CIERRE_CONFIRMADO" : "CIERRE_DESCARTADO",
                    conteo,
                    pedido.motivo(),
                    Map.of(),
                    ctx,
                    ahora());
            if (confirma) {
                marcar(dsl, incidente, conteo, ctx);
            }
            return null;
        });
    }

    /** Dentro de la transaccion de quien llama, con el incidente ya bloqueado. {@code false} si todavia no corresponde. */
    boolean siLeLlegoATodos(DSLContext dsl, Estado incidente, ContextoSesion ctx) {
        ConteoDeAvisos conteo = contar(dsl, incidente);
        if (!conteo.completo()) {
            return false;
        }
        marcar(dsl, incidente, conteo, ctx);
        return true;
    }

    /** «Notificado» dejo de ser cierto. Queda la fecha que tenia; al cerrarse sale el evento otra vez. */
    void reabrir(DSLContext dsl, Estado incidente, String motivo, ContextoSesion ctx) {
        if (incidente.notificadoEn().isPresent()) {
            incidentes.reabrirNotificacion(dsl, incidente.id());
            cierres.anotar(
                    dsl,
                    incidente.id(),
                    "REABIERTO",
                    contar(dsl, incidente),
                    motivo,
                    Map.of("notificadoEn", incidente.notificadoEn().get().toString()),
                    ctx,
                    ahora());
        }
    }

    /** Cambio la cantidad declarada: puede cerrarlo solo o dejar sin sosten que ya estuviera notificado. */
    void siCambioLoDeclarado(DSLContext dsl, Estado incidente, String motivo, ContextoSesion ctx) {
        if (incidente.notificadoEn().isEmpty()) {
            siLeLlegoATodos(dsl, incidente, ctx);
            return;
        }
        ConteoDeAvisos conteo = contar(dsl, incidente);
        boolean conCierre = cierres.ultimo(dsl, incidente.id(), "CONFIRMADO")
                .filter(c -> c.esDeEstosAfectados(conteo))
                .isPresent();
        if (!conteo.completo() && !conCierre) {
            reabrir(dsl, incidente, motivo, ctx);
        }
    }

    ConteoDeAvisos contar(DSLContext dsl, Estado incidente) {
        return afectados.contar(dsl, incidente.id(), ahora().minus(espera));
    }

    /** Toma el candado del incidente: cargas, confirmaciones, constancias y cierres van de a uno. */
    Estado conDatosPersonales(DSLContext dsl, UUID incidenteId) {
        var incidente = incidentes.estado(dsl, incidenteId).orElseThrow(CU55CerrarElAviso::noExiste);
        if (!incidente.datosPersonalesAfectados()) {
            // Avisar un incidente que no toco datos personales asusta sin motivo y gasta la credibilidad del canal.
            throw new ErrorDeNegocio(
                    CodigoError.de(55, 3), "Ese incidente no afecto datos personales: no hay a quien notificar.");
        }
        return incidente;
    }

    private void marcar(DSLContext dsl, Estado incidente, ConteoDeAvisos conteo, ContextoSesion ctx) {
        if (!incidentes.marcarNotificado(dsl, incidente.id(), ahora())) {
            return;
        }
        cierres.dejarSinEfecto(dsl, incidente.id(), ahora());
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "seguridad.titulares_notificados",
                        "incidente_seguridad",
                        incidente.id(),
                        Map.of(
                                "codigo", incidente.codigo(),
                                "declarados", String.valueOf(conteo.declarados()),
                                "avisados", String.valueOf(conteo.avisados()),
                                "porOtroMedio", String.valueOf(conteo.porOtroMedio()),
                                "sinEntregar", String.valueOf(conteo.sinEntregar())),
                        UUID.fromString(ctx.traza().id())));
    }

    static ErrorDeNegocio noExiste() {
        return new ErrorDeNegocio(CodigoError.de(55, 3), "Ese incidente no existe.");
    }

    private static ErrorDeNegocio sinEntregas() {
        return new ErrorDeNegocio(
                CodigoError.de(55, 8),
                "Todavia no le llego a nadie, hay avisos o listas pendientes, o los numeros no coinciden.");
    }

    private static ErrorDeNegocio invalido(String detalle) {
        return new ErrorDeNegocio(CodigoError.de(55, 10), detalle);
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
