package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso.Entrada;
import bo.aportaya.grupos.infraestructura.AdmisionRepositorio;
import bo.aportaya.grupos.infraestructura.CreacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** La cola del organizador dice si ya hay una recomendacion y si es suya, sin decir de quien es la ajena. */
class CU68PropuestaEnLaColaTest extends BaseDeCU68 {
    private CU68AceptarIngreso admision;
    private UUID solicitud;
    private UUID grupo;
    private UUID participante;
    private ContextoSesion organizador;

    @BeforeEach
    void prepararCola() {
        admision = new CU68AceptarIngreso(
                new Datos(dsl), new AdmisionRepositorio(), new Outbox("grupos"), Reloj.delSistema());
        grupo = grupoConCupoLibre();
        dslFixtura.execute("UPDATE grupos.grupo SET estado='ABIERTO_A_INSCRIPCION' WHERE id=?", grupo);
        new CreacionRepositorio().configurar(dslFixtura, grupo);
        var fila = dslFixtura.fetchOne(
                "SELECT id, usuario_id FROM grupos.participante WHERE grupo_id=? ORDER BY id LIMIT 1", grupo);
        participante = fila.get("id", UUID.class);
        dslFixtura.execute("UPDATE grupos.participante SET es_organizador=true WHERE id=?", participante);
        organizador = sesion(fila.get("usuario_id", UUID.class));
        criterioVigente();
        solicitud = postular(grupo, false, true, 900, 0).solicitudId();
    }

    private static ContextoSesion sesion(UUID usuario) {
        return ContextoSesion.de(
                usuario, "ORGANIZADOR", new Traza(UUID.randomUUID().toString()));
    }

    private CU68AceptarIngreso.Solicitud enLaCola(ContextoSesion quien) {
        return transaccion
                .execute(tx -> admision.pendientes(grupo, quien, "10.0.0.8"))
                .getFirst();
    }

    private void recomendar() {
        var entrada = new Entrada(solicitud, UUID.randomUUID(), "RECHAZAR", "Revisión humana documentada", 0, null);
        transaccion.execute(tx -> admision.proponer(entrada, organizador));
    }

    @Test
    void sinRecomendacionNoHayNadaPropio() {
        assertThat(enLaCola(organizador).propuesta()).isNull();
        assertThat(enLaCola(organizador).propuestaPropia()).isFalse();
    }

    @Test
    void laPropiaSeReconoce() {
        recomendar();
        assertThat(enLaCola(organizador).propuesta()).isEqualTo("RECHAZAR");
        assertThat(enLaCola(organizador).propuestaPropia()).isTrue();
    }

    @Test
    void laDeUnAdministradorAnteriorNoEsPropia() {
        recomendar();
        var nuevo = fixtura.usuario();
        dslFixtura.execute("UPDATE grupos.participante SET usuario_id=? WHERE id=?", nuevo, participante);
        assertThat(enLaCola(sesion(nuevo)).propuesta()).isEqualTo("RECHAZAR");
        assertThat(enLaCola(sesion(nuevo)).propuestaPropia()).isFalse();
    }
}
