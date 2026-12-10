package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.infraestructura.AdmisionRepositorio;
import bo.aportaya.grupos.infraestructura.CreacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D9 (H7.S5.M2 filas 17 y 18) contra PostgreSQL real y con el ROL REAL del servicio: leer las solicitudes de ingreso
 * o su historial deja una fila de rastro por postulante. Datos SINTETICOS.
 */
class CU68LecturaDelPostulanteTest extends BaseDeCU68 {
    private CU68AceptarIngreso admision;
    private UUID solicitud;
    private ContextoSesion administrador;
    private ContextoSesion backoffice;

    @BeforeEach
    void prepararExpediente() {
        admision = new CU68AceptarIngreso(
                new Datos(dsl), new AdmisionRepositorio(), new Outbox("grupos"), Reloj.delSistema());
        UUID grupo = grupoConCupoLibre();
        dslFixtura.execute("UPDATE grupos.grupo SET estado='ABIERTO_A_INSCRIPCION' WHERE id=?", grupo);
        new CreacionRepositorio().configurar(dslFixtura, grupo);
        var participante = dslFixtura.fetchOne(
                "SELECT id, usuario_id FROM grupos.participante WHERE grupo_id=? ORDER BY id LIMIT 1", grupo);
        dslFixtura.execute(
                "UPDATE grupos.participante SET es_organizador=true WHERE id=?", participante.get("id", UUID.class));
        administrador = sesion(participante.get("usuario_id", UUID.class), "ORGANIZADOR");
        backoffice = sesion(fixtura.usuario(), "BACKOFFICE");
        criterioVigente();
        solicitud = postular(grupo, false, true, 0, 4).solicitudId();
    }

    private ContextoSesion sesion(UUID usuario, String rol) {
        return ContextoSesion.de(usuario, rol, new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName(
            "rechaza · D9 filas 17 y 18: con el rol real, el historial y la cola de pendientes dejan 1 fila de rastro por postulante; sin origen no se lee")
    void lecturaDelPostulanteDejaRastro() {
        UUID postulante =
                (UUID) dslFixtura.fetchValue("SELECT usuario_id FROM grupos.solicitud_ingreso WHERE id = ?", solicitud);

        transaccion.execute(tx -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return admision.historial(solicitud, backoffice, "10.0.0.8");
        });
        assertThat(rastros(backoffice.usuarioId(), postulante)).isEqualTo(1);

        var pendientes = transaccion.execute(tx -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return admision.pendientes(grupoDeLaSolicitud(), administrador, "10.0.0.8");
        });
        assertThat(pendientes).isNotEmpty();
        assertThat(rastros(administrador.usuarioId(), postulante)).isEqualTo(1);

        var otro = sesion(fixtura.usuario(), "BACKOFFICE");
        assertThatThrownBy(() -> transaccion.execute(tx -> {
                    dsl.execute("SET LOCAL ROLE svc_grupos");
                    return admision.historial(solicitud, otro, null);
                }))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(rastros(otro.usuarioId(), postulante)).isZero();
    }

    private UUID grupoDeLaSolicitud() {
        return (UUID) dslFixtura.fetchValue("SELECT grupo_id FROM grupos.solicitud_ingreso WHERE id = ?", solicitud);
    }

    private long rastros(UUID consultor, UUID afectado) {
        return ((Number) dslFixtura.fetchValue(
                        "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?"
                                + " AND usuario_afectado_id = ?",
                        consultor,
                        afectado))
                .longValue();
    }
}
