package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.infraestructura.DeclaracionPepRepositorio;
import bo.aportaya.cumplimiento.infraestructura.MonitoreoLftRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-03 2a · la verificacion de identidad encontro a una persona expuesta politicamente y hay que revisarla.
 *
 * <p>Si ella misma ya lo declaro, su diligencia reforzada esta en curso y no se abre nada mas. Si no lo declaro, queda una
 * alerta en la bandeja de Cumplimiento: que lo haya callado es en si un factor de riesgo. Una persona la toma y abre el caso. No decide sobre la persona ni le
 * cambia la calificacion: eso lo hace alguien (regla 91.4). Idempotente por evento y por persona.
 */
@Service
public class CU03AvisoDePep {

    /** La fila de la semilla 08 que se levanta: la bandeja muestra su tipologia, asi que alli se lee si esta confirmado. */
    public enum Motivo {
        PEP("PEP_NO_DECLARADA"),
        PEP_SIN_CONFIRMAR("PEP_SIN_CONFIRMAR");

        private final String regla;

        Motivo(String regla) {
            this.regla = regla;
        }
    }

    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000c3");

    static final String CONSUMIDOR = "cumplimiento.verificacion_requiere_cumplimiento";

    public enum Desenlace {
        ALERTA_LEVANTADA,
        YA_DECLARADO,
        YA_HABIA_ALERTA,
        REPETIDO
    }

    private final Datos datos;
    private final DeclaracionPepRepositorio declaraciones;
    private final MonitoreoLftRepositorio monitoreo;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("cumplimiento");

    public CU03AvisoDePep(
            Datos datos, DeclaracionPepRepositorio declaraciones, MonitoreoLftRepositorio monitoreo, Reloj reloj) {
        this.datos = datos;
        this.declaraciones = declaraciones;
        this.monitoreo = monitoreo;
        this.reloj = reloj;
    }

    @Transactional
    public Desenlace aplicar(UUID eventoId, UUID correlationId, UUID verificacionId, UUID usuarioId, Motivo motivo) {
        ContextoSesion sistema = ContextoSesion.deSistema(PROCESO, new Traza(correlationId.toString()));
        return datos.conContexto(sistema, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return Desenlace.REPETIDO;
            }
            // Dos avisos de la misma persona a la vez levantan una sola alerta.
            dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "alerta_pep:" + usuarioId);
            if (declaraciones.esPepVigente(dsl, usuarioId)) {
                return Desenlace.YA_DECLARADO;
            }
            UUID regla = regla(dsl, motivo);
            // Un indicio no suma nada a lo confirmado; lo confirmado si suma a un indicio.
            if (monitoreo.tieneAlertaSinCerrar(dsl, regla, usuarioId)
                    || monitoreo.tieneAlertaSinCerrar(dsl, regla(dsl, Motivo.PEP), usuarioId)) {
                return Desenlace.YA_HABIA_ALERTA;
            }
            monitoreo.levantarAlerta(
                    dsl,
                    regla,
                    usuarioId,
                    null,
                    BigDecimal.ZERO,
                    "{\"origen\":\"verificacion_de_identidad\",\"verificacionId\":\"" + verificacionId + "\"}",
                    "ALTA",
                    reloj.ahora().atOffset(ZoneOffset.UTC));
            return Desenlace.ALERTA_LEVANTADA;
        });
    }

    private UUID regla(DSLContext dsl, Motivo motivo) {
        return monitoreo
                .reglaPorCodigo(dsl, motivo.regla)
                .orElseThrow(() -> new IllegalStateException("Falta la regla " + motivo.regla + " (semilla 08)"));
    }
}
