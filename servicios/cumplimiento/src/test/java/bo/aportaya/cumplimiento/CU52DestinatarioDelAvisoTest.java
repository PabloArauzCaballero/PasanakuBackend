package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaReclamo;
import bo.aportaya.cumplimiento.aplicacion.DestinatarioDelAvisoDeReclamo;
import bo.aportaya.cumplimiento.dominio.DestinatarioDeReclamo;
import bo.aportaya.cumplimiento.infraestructura.DestinatarioDeReclamoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-52 · «a quien avisar de este reclamo», con el rol REAL del servicio ({@code svc_cumplimiento}). Datos SINTETICOS. */
class CU52DestinatarioDelAvisoTest extends BaseDeCumplimiento {

    private DestinatarioDelAvisoDeReclamo destinatarios;
    private TransactionTemplate comoServicio;
    private String punto;

    @BeforeEach
    void escenario() {
        punto = "APP-" + UUID.randomUUID().toString().substring(0, 8);
        gobiernoFixtura.puntoDeReclamo(punto, "APP", true);
        var fuente = ComoElServicio.conRol("svc_cumplimiento");
        var dslDelServicio = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        comoServicio = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        destinatarios = new DestinatarioDelAvisoDeReclamo(
                new Datos(dslDelServicio), new DestinatarioDeReclamoRepositorio(), Instant::now);
    }

    private static ContextoSesion como(UUID usuario, String rol) {
        return ContextoSesion.de(usuario, rol, new Traza(UUID.randomUUID().toString()));
    }

    private UUID reclamoDe(UUID persona) {
        return transaccion
                .execute(t -> reclamoCU.ingresar(
                        new EntradaReclamo(persona, punto, "SERVICIO", "la app", null, "texto sintetico", "APP", null),
                        como(persona, "PARTICIPANTE")))
                .reclamoId();
    }

    private Optional<DestinatarioDeReclamo> preguntar(UUID agregado, boolean esInstancia, UUID quien) {
        return comoServicio.execute(
                t -> destinatarios.de(agregado, esInstancia, como(quien, "SERVICIO_NOTIFICACIONES"), "10.0.0.7"));
    }

    private int rastros(UUID consultor, UUID afectado) {
        return (Integer) dslFixtura.fetchValue(
                """
                SELECT count(*)::int FROM comun.registro_acceso_datos
                 WHERE usuario_consultor_id = ?::uuid AND usuario_afectado_id = ?::uuid
                """,
                consultor.toString(),
                afectado.toString());
    }

    @Test
    @DisplayName("Dado un reclamo con una instancia superior · Cuando notificaciones pregunta a quien avisar · "
            + "Entonces recibe la persona y el codigo y cada lectura deja rastro")
    void correcto() {
        UUID persona = fixtura.usuario();
        UUID cuentaDeServicio = fixtura.usuario();
        UUID reclamo = reclamoDe(persona);
        UUID instancia = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.instancia_reclamo (id, reclamo_id, instancia, fecha_elevacion, estado)
                VALUES (?::uuid, ?::uuid, 'REGULADOR', now(), 'PRESENTADA')
                """,
                instancia.toString(),
                reclamo.toString());

        var delReclamo = preguntar(reclamo, false, cuentaDeServicio);
        var deLaInstancia = preguntar(instancia, true, cuentaDeServicio);

        assertThat(delReclamo).hasValueSatisfying(d -> {
            assertThat(d.usuarioId()).isEqualTo(persona);
            assertThat(d.codigo()).isNotBlank();
        });
        assertThat(deLaInstancia).isEqualTo(delReclamo);
        assertThat(rastros(cuentaDeServicio, persona)).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dado un identificador que no es de un reclamo ni de su instancia · Cuando notificaciones pregunta a quien avisar · "
                    + "Entonces no recibe a nadie y no queda rastro")
    void inexistente() {
        UUID persona = fixtura.usuario();
        UUID cuentaDeServicio = fixtura.usuario();
        UUID reclamo = reclamoDe(persona);

        assertThat(preguntar(UUID.randomUUID(), false, cuentaDeServicio)).isEmpty();
        assertThat(preguntar(reclamo, true, cuentaDeServicio)).isEmpty();
        assertThat(rastros(cuentaDeServicio, persona)).isZero();
    }
}
