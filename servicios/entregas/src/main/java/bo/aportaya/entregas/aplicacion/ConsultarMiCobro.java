package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.LecturaDeEntrega.Deduccion;
import bo.aportaya.entregas.dominio.LecturaDeEntrega.MiCuenta;
import bo.aportaya.entregas.dominio.LecturaDeEntrega.MiEntrega;
import bo.aportaya.entregas.dominio.puertos.ParticipacionEnGrupo;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * B-34 (EJEC10) · CU-22 + CU-18 vistos por el BENEFICIARIO: su entrega en un grupo y su cuenta destino. La persona sale
 * del token; su participacion la confirma {@code grupos} FUERA de la transaccion (invariante 6). No integra → 403
 * AP-CU22-19; grupos no responde → 503 AP-CU22-18 (falla cerrado, no se muestra nada).
 */
@Service
public class ConsultarMiCobro {

    private final ParticipacionEnGrupo participaciones;
    private final LecturaDeMiCobro lectura;

    public ConsultarMiCobro(ParticipacionEnGrupo participaciones, LecturaDeMiCobro lectura) {
        this.participaciones = participaciones;
        this.lectura = lectura;
    }

    /** {@code turnoEnProceso}: el turno que ya llego y todavia no se pago, sin decir por que. */
    public record MiCobro(
            UUID grupoId,
            Optional<MiCuenta> cuenta,
            Optional<MiEntrega> entrega,
            List<Deduccion> deducciones,
            Optional<UUID> turnoEnProceso) {}

    public MiCobro ver(UUID grupoId, String ip, ContextoSesion ctx) {
        var participacion = participaciones.deQuienConsulta(grupoId).orElseThrow(() -> new PertenenciaNoConfirmada());
        if (!participacion.integra()) {
            throw new NoEsIntegrante();
        }
        return lectura.leer(grupoId, participacion.participanteId(), ip, ctx);
    }

    /** AP-CU22-19 · 403: quien consulta no integra ese grupo. */
    public static class NoEsIntegrante extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public NoEsIntegrante() {
            super(CodigoError.de(22, 19), "No integras ese grupo: no hay cobro tuyo que mostrar.");
        }
    }

    /** AP-CU22-18 · 503: grupos no confirmo la pertenencia; no se muestra nada (falla cerrado). */
    public static class PertenenciaNoConfirmada extends ErrorDeNegocio {
        private static final long serialVersionUID = 1L;

        public PertenenciaNoConfirmada() {
            super(CodigoError.de(22, 18), "No pudimos confirmar tu lugar en el grupo: proba de nuevo en un rato.");
        }
    }
}
