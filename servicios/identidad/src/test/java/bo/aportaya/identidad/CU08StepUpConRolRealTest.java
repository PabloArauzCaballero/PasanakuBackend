package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.ReglasDeGobierno;
import bo.aportaya.identidad.dominio.puertos.EvidenciaDeStepUp;
import bo.aportaya.identidad.infraestructura.EvidenciaStepUpConsumidaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * El step-up de los actos de gobierno con el ROL REAL del servicio ({@code svc_identidad}, RLS forzada), no como el
 * superusuario de las demas pruebas, que no ve las politicas de fila. Antes {@link ReglasDeGobierno#exigirStepUp}
 * consumia la evidencia sin el contexto de la sesion y la politica rechazaba el INSERT con 42501 (hallado por el
 * lote F; reproduccion en docs/trabajo/2026-11-30-gu-b-stepup-rls/evidencia/reproduccion-rls.txt).
 *
 * <p><b>Doble declarado</b> (regla 65): solo la validacion de la FIRMA del JWT. La evidencia es el {@code jti} en
 * texto; el consumo va a la tabla real con {@link EvidenciaStepUpConsumidaRepositorio}.
 */
class CU08StepUpConRolRealTest {

    private static DSLContext dsl;
    private static TransactionTemplate transaccion;
    private static FixturaDeIdentidad fixtura;
    private static ReglasDeGobierno reglas;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        fixtura = new FixturaDeIdentidad(dsl);
        var consumidas = new EvidenciaStepUpConsumidaRepositorio(dsl);
        EvidenciaDeStepUp firmaDoble = (actor, evidencia, acto, recurso) -> consumidas.consumir(
                UUID.fromString(evidencia),
                actor,
                "ADMIN",
                OffsetDateTime.now(),
                OffsetDateTime.now().plusMinutes(5));
        reglas = new ReglasDeGobierno(firmaDoble, new Datos(dsl));
    }

    @Test
    @DisplayName("rls: con el rol real del servicio, exigir step-up consume la evidencia sin 42501")
    void consumeConElRolReal() {
        UUID operador = fixtura.usuario("+5917" + ThreadLocalRandom.current().nextInt(1_000_000, 9_999_999));
        UUID jti = UUID.randomUUID();

        exigirComoServicio(operador, jti);

        assertThat(dsl.fetchValue("SELECT count(*)::int FROM identidad.evidencia_step_up_consumida WHERE jti = ?", jti))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rls: con el rol real del servicio, la misma evidencia en un segundo acto se rechaza con AP-CU08-09")
    void segundoUsoConElRolReal() {
        UUID operador = fixtura.usuario("+5917" + ThreadLocalRandom.current().nextInt(1_000_000, 9_999_999));
        UUID jti = UUID.randomUUID();
        exigirComoServicio(operador, jti);

        assertThatThrownBy(() -> exigirComoServicio(operador, jti))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("segundo factor");
    }

    private static void exigirComoServicio(UUID operador, UUID jti) {
        transaccion.execute(estado -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            reglas.exigirStepUp(
                    ContextoSesion.de(
                            operador, "BACKOFFICE", new Traza(UUID.randomUUID().toString())),
                    jti.toString(),
                    bo.aportaya.identidad.dominio.ActoDeGobierno.DAR_DE_BAJA_OPERADOR,
                    UUID.randomUUID());
            return null;
        });
    }
}
