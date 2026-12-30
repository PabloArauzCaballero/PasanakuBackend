package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso.Entrada;
import bo.aportaya.grupos.dominio.DecisionDeIngreso;
import bo.aportaya.grupos.infraestructura.AdmisionRepositorio;
import bo.aportaya.grupos.infraestructura.CreacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-68 · AP-CU68-17: quien espera su propio cupo no resuelve la solicitud de quien compite por él. */
class CU68QuienPidioEntrarTest extends BaseDeCU68 {

    private final CU68AceptarIngreso admision =
            new CU68AceptarIngreso(new Datos(dsl), new AdmisionRepositorio(), new Outbox("grupos"), Reloj.delSistema());

    private ContextoSesion sesion(UUID usuario, String rol) {
        return ContextoSesion.de(usuario, rol, new Traza(UUID.randomUUID().toString()));
    }

    private DecisionDeIngreso resolverComoServicio(Entrada entrada, UUID operador) {
        return transaccion.execute(tx -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return admision.resolver(entrada, sesion(operador, "BACKOFFICE"));
        });
    }

    @Test
    @DisplayName("rls: con su propia solicitud pendiente no resuelve la de otra persona; cuando ya no la tiene, sí")
    void quienPidioEntrarNoResuelve() {
        UUID grupo = grupoConCupoLibre();
        dslFixtura.execute("UPDATE grupos.grupo SET estado='ABIERTO_A_INSCRIPCION' WHERE id=?", grupo);
        new CreacionRepositorio().configurar(dslFixtura, grupo);
        UUID organizador = dslFixtura
                .fetchOne("SELECT usuario_id FROM grupos.participante WHERE grupo_id=? ORDER BY id LIMIT 1", grupo)
                .get(0, UUID.class);
        dslFixtura.execute(
                "UPDATE grupos.participante SET es_organizador=true WHERE grupo_id=? AND usuario_id=?",
                grupo,
                organizador);
        criterioVigente();
        UUID solicitud = postular(grupo, false, true, 0, 4, true).solicitudId();
        var propuesta = transaccion.execute(tx -> admision.proponer(
                new Entrada(solicitud, UUID.randomUUID(), "ACEPTAR", "Cumple y hay lugar", 0, null),
                sesion(organizador, "ORGANIZADOR")));
        var entrada = new Entrada(solicitud, UUID.randomUUID(), "ACEPTAR", "Revisión", 1, propuesta.id());
        UUID operador = fixtura.usuario();
        dslFixtura.execute(
                "INSERT INTO grupos.solicitud_ingreso (id, grupo_id, usuario_id, cupos_solicitados, estado, fecha_solicitud) VALUES (gen_random_uuid(), ?, ?, 1, 'PENDIENTE', now())",
                grupo,
                operador);

        assertThatThrownBy(() -> resolverComoServicio(entrada, operador))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU68-17"));

        dslFixtura.execute(
                "UPDATE grupos.solicitud_ingreso SET estado='EXPIRADA', fecha_resolucion=now(), revisada_por=? WHERE grupo_id=? AND usuario_id=?",
                organizador,
                grupo,
                operador);
        assertThat(resolverComoServicio(entrada, operador).participanteId()).isNotNull();
    }
}
