package bo.aportaya.cumplimiento;

import bo.aportaya.cumplimiento.aplicacion.RegistrarRevisionDeConocimiento;
import bo.aportaya.cumplimiento.aplicacion.RegistrarRevisionDeConocimiento.Registrada;
import bo.aportaya.cumplimiento.dominio.RevisionDeConocimiento.Resultado;
import bo.aportaya.cumplimiento.infraestructura.CalificacionRiesgoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.RevisionDeConocimientoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/** Una revision que vencio hace cinco dias y la persona de Cumplimiento que la registra, con el rol real del servicio (R-UIF-25). */
abstract class EscenarioDeRevision extends EscenarioDePlazos {

    protected static final String QUE_SE_MIRO = "Datos, ocupacion y movimientos del periodo, sin cambios";
    protected static final String DONDE = "EXP-2030-0001";

    protected UUID persona;
    protected UUID calificacion;
    protected ContextoSesion analista;

    @BeforeEach
    void unaRevisionVencida() {
        persona = casos.revision("2030-06-10", 6);
        calificacion = casos.calificacionDe(persona);
        analista = operador();
    }

    protected ContextoSesion operador() {
        return como(fixtura.usuario());
    }

    protected static ContextoSesion como(UUID quien) {
        return ContextoSesion.de(
                quien, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    protected static RegistrarRevisionDeConocimiento a(Instant ahora) {
        return new RegistrarRevisionDeConocimiento(
                new Datos(dsl),
                new RevisionDeConocimientoRepositorio(),
                new CalificacionRiesgoRepositorio(),
                Reloj.fijo(ahora));
    }

    protected Registrada registrar(ContextoSesion quien, Resultado resultado, String fundamento, Instant ahora) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_cumplimiento");
            return a(ahora).registrar(calificacion, resultado, fundamento, DONDE, quien);
        });
    }

    protected Registrada registrar() {
        return registrar(analista, Resultado.RATIFICADA, QUE_SE_MIRO, HOY);
    }
}
