package bo.aportaya.transparencia.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.transparencia.infraestructura.LogroPendienteRepositorio;
import bo.aportaya.transparencia.infraestructura.LogroPendienteRepositorio.Pendiente;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Vuelve a evaluar «Grupo perfecto» en los grupos que cerraron su ciclo con un expediente de atraso todavia abierto.
 *
 * <p>Se pregunta por tiempo y no por aviso porque un expediente tambien se cierra al vencer un plazo, y eso no avisa nadie.
 * Pregunta a los duenos con {@link OtorgarGrupoPerfecto}, el mismo caso de uso del cierre: aca no se decide nada.
 *
 * <p>Cada grupo por separado: si uno falla o los duenos no responden, queda pendiente para la proxima vuelta y no frena a
 * los demas. Repetir no otorga dos veces: el logro es unico por grupo y ciclo, y resolver exige que siga pendiente.
 */
@Service
public class RevisarGruposPerfectosPendientes {

    private static final Logger BITACORA = LoggerFactory.getLogger(RevisarGruposPerfectosPendientes.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000c1c2");
    private static final int POR_VUELTA = 200;

    /** Lo que dejo una vuelta. {@code edadDeLaMasVieja} es cero si no espera ninguna. */
    public record Vuelta(int otorgados, int descartados, int siguen, int conError, Duration edadDeLaMasVieja) {}

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final LogroPendienteRepositorio pendientes;
    private final OtorgarGrupoPerfecto otorgar;
    private final Reloj reloj;

    public RevisarGruposPerfectosPendientes(
            Datos datos,
            TransactionTemplate transaccion,
            LogroPendienteRepositorio pendientes,
            OtorgarGrupoPerfecto otorgar,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.pendientes = pendientes;
        this.otorgar = otorgar;
        this.reloj = reloj;
    }

    public Vuelta revisar(Traza traza) {
        var ctx = ContextoSesion.deSistema(PROCESO, traza);
        List<Pendiente> porVer = transaccion.execute(t ->
                datos.conContexto(ctx, dsl -> pendientes.porRevisar(dsl, OtorgarGrupoPerfecto.CODIGO, POR_VUELTA)));
        int otorgados = 0;
        int descartados = 0;
        int siguen = 0;
        int conError = 0;
        for (Pendiente p : porVer) {
            try {
                switch (transaccion.execute(t -> uno(p))) {
                    case OTORGADO, YA_OTORGADO -> otorgados++;
                    case NO_CORRESPONDE -> descartados++;
                    case PENDIENTE_DE_EXPEDIENTES -> siguen++;
                }
            } catch (RuntimeException fallo) {
                conError++;
                // Se anota que se la miro: asi una que siempre falla no tapa a las demas en la proxima vuelta.
                anotar(p, "PENDIENTE", ctx);
                BITACORA.warn(
                        "grupo perfecto pendiente {} (grupo {}): no se pudo evaluar, sigue pendiente ({})",
                        p.id(),
                        p.grupoId(),
                        fallo.getClass().getSimpleName());
            }
        }
        var masVieja = transaccion.execute(t -> datos.conContexto(ctx, pendientes::masVieja));
        var edad = masVieja.map(desde -> Duration.between(desde.toInstant(), reloj.ahora()))
                .orElse(Duration.ZERO);
        return new Vuelta(otorgados, descartados, siguen, conError, edad);
    }

    /** El logro y el cierre del pendiente, juntos: o quedan los dos o ninguno. */
    private OtorgarGrupoPerfecto.Resultado uno(Pendiente p) {
        // Con la traza del cierre del ciclo, no la de la vuelta: el caso se sigue de punta a punta.
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(p.correlationId().toString()));
        var resultado = otorgar.alCerrarElCiclo(p.grupoId(), p.ciclo(), ctx);
        String estado =
                switch (resultado) {
                    case OTORGADO, YA_OTORGADO -> "OTORGADO";
                    case NO_CORRESPONDE -> "NO_CORRESPONDE";
                    case PENDIENTE_DE_EXPEDIENTES -> "PENDIENTE";
                };
        anotar(p, estado, ctx);
        if (!"PENDIENTE".equals(estado)) {
            BITACORA.info("grupo perfecto pendiente {} (grupo {}) -> {}", p.id(), p.grupoId(), estado);
        }
        return resultado;
    }

    private void anotar(Pendiente p, String estado, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        transaccion.executeWithoutResult(t -> datos.conContexto(ctx, dsl -> {
            if ("PENDIENTE".equals(estado)) {
                pendientes.revisada(dsl, p.id(), ahora);
            } else {
                pendientes.resolver(dsl, p.id(), estado, ahora);
            }
            return null;
        }));
    }
}
