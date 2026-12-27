package bo.aportaya.conversaciones.infraestructura.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.plataforma.pruebas.GrupoComoElServicio;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.jooq.SQLDialect;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.util.backoff.BackOff;

/** CU-145 · la base corta la conexion con la baja a medio aplicar, con el grupo de conexiones que usa el servicio. */
class ConexionCortadaRepositorioTest {

    private static final OffsetDateTime AHORA = OffsetDateTime.of(2026, 12, 27, 12, 0, 0, 0, ZoneOffset.UTC);

    @Test
    @DisplayName("la baja cortada en medio de la transaccion se reintenta sin tope, y al repetirla se aplica")
    void cortadaEnMedio() throws Exception {
        UUID socio = UUID.randomUUID();
        UUID usuario = usuario();
        try (var grupo = grupo(null)) {
            var miembros = sobre(grupo);
            assertThat(miembros.aplicar(socio, usuario, RolDeSocio.ATENCION, true, 1, AHORA))
                    .isTrue();

            CompletableFuture<Boolean> baja;
            try (Connection retiene = reteniendo(socio)) {
                baja = CompletableFuture.supplyAsync(
                        () -> miembros.aplicar(socio, usuario, RolDeSocio.ATENCION, false, 2, AHORA));
                cortarAlQueEspera(baja);
                retiene.rollback();
            }

            var falla = catchThrowableOfType(ExecutionException.class, () -> baja.get(20, TimeUnit.SECONDS));
            assertThat(falla).hasCauseInstanceOf(TransactionSystemException.class);
            assertThat(espera((Exception) falla.getCause())).as("sin tope").isNotNull();
            assertThat(miembros.rolActivo(socio, usuario)).contains(RolDeSocio.ATENCION);

            assertThat(miembros.aplicar(socio, usuario, RolDeSocio.ATENCION, false, 2, AHORA))
                    .isTrue();
            assertThat(miembros.rolActivo(socio, usuario)).isEmpty();
        }
    }

    @Test
    @DisplayName(
            "la baja que no consigue el bloqueo a tiempo se reintenta sin tope, aunque restaurar el rol tambien falle")
    void sinElBloqueo() throws Exception {
        UUID socio = UUID.randomUUID();
        UUID usuario = usuario();
        try (var grupo = grupo("SET lock_timeout = '200ms'")) {
            var miembros = sobre(grupo);
            miembros.aplicar(socio, usuario, RolDeSocio.ATENCION, true, 1, AHORA);
            try (Connection retiene = reteniendo(socio)) {
                sinTopeYConEco(miembros, socio, usuario, "55P03");
                retiene.rollback();
            }
        }
    }

    @Test
    @DisplayName(
            "la baja que encuentra la base en solo lectura se reintenta sin tope, aunque restaurar el rol tambien falle")
    void enSoloLectura() {
        try (var grupo = grupo("SET default_transaction_read_only = on")) {
            var miembros = sobre(grupo);
            sinTopeYConEco(miembros, UUID.randomUUID(), usuario(), "25006");
        }
    }

    private static void sinTopeYConEco(MiembrosDelSocioPorReplica miembros, UUID socio, UUID usuario, String estado) {
        var falla = catchThrowableOfType(
                DataAccessException.class,
                () -> miembros.aplicar(socio, usuario, RolDeSocio.ATENCION, false, 2, AHORA));
        assertThat(falla.sqlState()).isEqualTo(estado);
        assertThat(falla.getSuppressed())
                .singleElement()
                .isInstanceOfSatisfying(DataAccessException.class, eco -> assertThat(eco.sqlState())
                        .isEqualTo("25P02"));
        assertThat(espera(falla)).as("sin tope").isNotNull();
    }

    private static BackOff espera(Exception falla) {
        return ReintentoDeMiembros.espera(
                new ConsumerRecord<>(ConsumidorDeMiembrosKafka.TEMA, 0, 0, "k", "v"), falla, 7);
    }

    private static HikariDataSource grupo(String alConectar) {
        return GrupoComoElServicio.conRol("svc_conversaciones", 2, alConectar);
    }

    private static MiembrosDelSocioPorReplica sobre(DataSource grupo) {
        return new MiembrosDelSocioPorReplica(
                DSL.using(new TransactionAwareDataSourceProxy(grupo), SQLDialect.POSTGRES),
                new DataSourceTransactionManager(grupo));
    }

    private static Connection reteniendo(UUID socio) throws SQLException {
        Connection retiene = BaseDePrueba.conexion();
        retiene.setAutoCommit(false);
        try (var s = retiene.prepareStatement(
                "SELECT 1 FROM conversaciones.miembro_socio_chat WHERE socio_comercial_id = ? FOR UPDATE")) {
            s.setObject(1, socio);
            assertThat(s.executeQuery().next()).isTrue();
        }
        return retiene;
    }

    private static UUID usuario() {
        UUID id = UUID.randomUUID();
        new JdbcTemplate(ComoElServicio.dueno())
                .update(
                        """
                        INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento,
                        estado, nivel_kyc, idioma, zona_horaria, fecha_registro) VALUES (?, ?, 'Corte', 'Prueba', ?,
                        DATE '1990-01-01', 'ACTIVO', 'COMPLETO', 'es', 'America/La_Paz', now())
                        """,
                        id,
                        "COR-" + id.toString().substring(0, 8),
                        "+59169" + (100_000 + Math.floorMod(id.hashCode(), 900_000)));
        return id;
    }

    private static void cortarAlQueEspera(CompletableFuture<?> curso) {
        var dueno = new JdbcTemplate(ComoElServicio.dueno());
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (dueno.queryForList(
                        """
                        SELECT pg_terminate_backend(pid) FROM pg_stat_activity
                         WHERE cardinality(pg_blocking_pids(pid)) > 0 AND query LIKE '%miembro_socio_chat%'
                        """)
                .isEmpty()) {
            assertThat(curso).as("termino sin esperar").isNotDone();
            assertThat(System.nanoTime()).as("nunca quedo esperando").isLessThan(limite);
            Thread.onSpinWait();
        }
    }
}
