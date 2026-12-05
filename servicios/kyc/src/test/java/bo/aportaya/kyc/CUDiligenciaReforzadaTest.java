package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.kyc.aplicacion.LecturasDelExpediente;
import bo.aportaya.kyc.dominio.HechosDeVerificacion;
import bo.aportaya.kyc.infraestructura.RegistroDeAccesoRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.kyc.infraestructura.RevisionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * R-UIF-09 (H4.S3.M4) · la lectura que respalda {@code comprobarDiligenciaReforzada}, contra PostgreSQL real y con el
 * ROL REAL del servicio ({@code svc_kyc}): quien pregunta es la identidad de servicio de organizador, por la
 * verificacion de OTRA persona, y la politica de fila no se la abriria sin el rol de sistema acotado a esta lectura.
 *
 * <p>Tres niveles: correcto (aprobada, con su titular y nivel); limite (pendiente: existe pero no esta aprobada);
 * invalido (un id que no existe es vacio, no un error).
 */
class CUDiligenciaReforzadaTest {

    private static DSLContext dsl;
    private static TransactionTemplate transaccion;

    private final LecturasDelExpediente lecturas =
            new LecturasDelExpediente(
                    new RevisionRepositorio(),
                    new RegistroRepositorio(),
                    new RegistroDeAccesoRepositorio(),
                    new Datos(dsl),
                    Reloj.delSistema());

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
    }

    private UUID verificacion(UUID usuario, String nivel, String estado) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO kyc.verificacion_kyc (id, usuario_id, nivel_solicitado, estado, proveedor, iniciada_en)
                VALUES (?, ?, ?, ?, 'simulador', now())
                """,
                id,
                usuario,
                nivel,
                estado);
        return id;
    }

    private Optional<HechosDeVerificacion> comoOrganizador(UUID verificacionId) {
        var ctx = ContextoSesion.de(
                UUID.randomUUID(),
                "SERVICIO_ORGANIZADOR",
                new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_kyc");
            return lecturas.hechosDe(verificacionId, ctx);
        });
    }

    @Test
    @DisplayName(
            "correcto: una verificacion AVANZADO aprobada devuelve su titular, APROBADA y el nivel, aunque pregunte"
                    + " un servicio por OTRA persona")
    void aprobada() {
        UUID titular = UUID.randomUUID();
        UUID id = verificacion(titular, "AVANZADO", "APROBADA");

        var hechos = comoOrganizador(id).orElseThrow();

        assertThat(hechos.aprobada()).isTrue();
        assertThat(hechos.de(titular)).isTrue();
        assertThat(hechos.de(UUID.randomUUID())).isFalse();
        assertThat(hechos.nivel()).isEqualTo("AVANZADO");
    }

    @Test
    @DisplayName("limite: una verificacion pendiente existe pero no esta aprobada")
    void pendiente() {
        UUID id = verificacion(UUID.randomUUID(), "AVANZADO", "PENDIENTE");

        assertThat(comoOrganizador(id))
                .hasValueSatisfying(h -> assertThat(h.aprobada()).isFalse());
    }

    @Test
    @DisplayName("invalido: un id que no existe es vacio, no un error")
    void inexistente() {
        assertThat(comoOrganizador(UUID.randomUUID())).isEmpty();
    }
}
