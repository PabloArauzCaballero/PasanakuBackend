package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.auditoria.aplicacion.CU07EjercerDerechos.EntradaDerechos;
import bo.aportaya.auditoria.dominio.RespuestaFija;
import bo.aportaya.auditoria.dominio.SolicitudDeDatos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;

/** CU-07 con el rol real del servicio: una persona que pide y dos de Cumplimiento. */
abstract class BaseDeDerechos extends BaseDeAuditoria {

    protected static final String MOTIVO = "Sin saldo, sin deuda y sin grupos activos";
    /** Lo que quien atiende escribe para adentro: la persona no lo puede ver. */
    protected static final String NOTA = "Nota interna sintetica: esto no sale";

    protected ContextoSesion persona;
    protected ContextoSesion una;
    protected ContextoSesion otra;

    @BeforeEach
    void personas() {
        persona = sesion(fixtura.usuario(), "PARTICIPANTE");
        una = sesion(fixtura.usuario(), "BACKOFFICE");
        otra = sesion(fixtura.usuario(), "BACKOFFICE");
    }

    protected static ContextoSesion sesion(UUID quien, String rol) {
        return ContextoSesion.de(quien, rol, new Traza(UUID.randomUUID().toString()));
    }

    protected static <T> T hacer(Supplier<T> accion) {
        return transaccion.execute(t -> accion.get());
    }

    protected SolicitudDeDatos pedir(String tipo) {
        return pedir(persona, tipo, UUID.randomUUID());
    }

    protected static SolicitudDeDatos pedir(ContextoSesion quien, String tipo, UUID clave) {
        return hacer(() -> derechosCU.ejecutar(
                new EntradaDerechos(
                        quien.usuarioId(), tipo, "Quiero ejercer mi derecho sobre mis datos", Optional.empty()),
                clave,
                quien));
    }

    protected static SolicitudDeDatos responder(UUID id, RespuestaFija respuesta, ContextoSesion quien) {
        return hacer(() -> atenderCU.responder(id, respuesta, Optional.of(NOTA), quien));
    }

    protected static SolicitudDeDatos proponer(UUID id, LocalDate ultimaActividad, ContextoSesion quien) {
        return hacer(() -> atenderCU.proponerBorrado(id, ultimaActividad, MOTIVO, quien));
    }

    protected static SolicitudDeDatos confirmar(UUID id, ContextoSesion quien) {
        return hacer(() -> atenderCU.confirmarBorrado(id, quien));
    }

    protected static String codigoDe(org.assertj.core.api.ThrowableAssert.ThrowingCallable accion) {
        ErrorDeNegocio e = catchThrowableOfType(ErrorDeNegocio.class, accion);
        return e == null ? "sin rechazo" : e.codigo().valor();
    }

    /** La estrategia y el estado del plan que quedo para esa solicitud. */
    protected static String plan(UUID solicitudId) {
        return dslFixtura
                .fetch(
                        "SELECT estrategia || ' ' || estado FROM auditoria.proceso_anonimizacion WHERE solicitud_id = ?",
                        solicitudId)
                .getValues(0, String.class)
                .toString();
    }
}
