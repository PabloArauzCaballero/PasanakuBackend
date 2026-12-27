package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.conversaciones.infraestructura.chat.MiembrosDelSocioPorReplica;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/** Condicion 120 · lo que quedo sin verificar no se abre con una version anterior a la que fallo. */
class CU155SinVerificarRepositorioTest extends BaseDelChat {

    private MiembrosDelSocioPorReplica replica;
    private UUID socio;
    private UUID persona;

    @BeforeEach
    void preparar() {
        var fuente = ComoElServicio.conRol("svc_conversaciones");
        replica = new MiembrosDelSocioPorReplica(
                DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES),
                new DataSourceTransactionManager(fuente));
        socio = socios.socio("Socio de prueba", "https://cdn.ejemplo.invalid/logo.png");
        persona = usuario();
    }

    @Test
    @DisplayName("cuadre: marcar no avanza la version aplicada; el reproceso de la que fallo corrige y limpia la marca")
    void elReprocesoCorrige() {
        aplicar(true, 1);
        assertThat(marcar(2)).isTrue();
        assertThat(activo()).isFalse();
        assertThat(columna("version_origen")).isEqualTo(1L);
        assertThat(columna("version_sin_aplicar")).isEqualTo(2L);
        assertThat(cuantasSinVerificar()).isPositive();

        assertThat(aplicar(true, 2)).isTrue();
        assertThat(activo()).isTrue();
        assertThat(columna("version_sin_aplicar")).isNull();
        // Reprocesado v2 y antes de v3, un aviso viejo no toca nada.
        assertThat(aplicar(false, 1)).isFalse();
        assertThat(marcar(1)).isFalse();
        assertThat(marcar(2)).isFalse();
        assertThat(activo()).isTrue();
        assertThat(aplicar(false, 3)).isTrue();
        assertThat(activo()).isFalse();
    }

    @Test
    @DisplayName("rechaza abrir con una version menor que la que fallo, y conserva la mayor de las que fallaron")
    void unaViejaNoAbre() {
        aplicar(true, 1);
        marcar(4);
        marcar(3);
        assertThat(columna("version_sin_aplicar")).isEqualTo(4L);
        assertThat(aplicar(true, 2)).isFalse();
        assertThat(aplicar(true, 3)).isFalse();
        assertThat(activo()).isFalse();
        assertThat(aplicar(true, 5)).isTrue();
        assertThat(activo()).isTrue();
    }

    @Test
    @DisplayName("rechaza abrir sin fila previa: la marca la crea negada, incluso para la version cero")
    void sinFilaPrevia() {
        assertThat(marcar(2)).isTrue();
        assertThat(activo()).isFalse();
        assertThat(aplicar(true, 1)).isFalse();
        assertThat(activo()).isFalse();
        assertThat(aplicar(true, 2)).isTrue();
        assertThat(activo()).isTrue();

        persona = usuario();
        marcar(0);
        assertThat(aplicar(true, 0)).isTrue();
    }

    @Test
    @DisplayName("rechaza reabrir con el reproceso de lo que fallo si una replica anterior ya aplico algo posterior")
    void laReplicaAnteriorAplicoUnaPosterior() {
        aplicar(true, 1);
        marcar(3);
        long antes = cuantasSinVerificar();
        comoLaVersionAnterior(false, 4);
        assertThat(cuantasSinVerificar()).isEqualTo(antes - 1); // ya no hay nada por verificar

        assertThat(aplicar(true, 3)).isFalse();
        assertThat(activo()).isFalse();
        assertThat(columna("version_origen")).isEqualTo(4L);
        assertThat(columna("version_sin_aplicar")).isNull();
    }

    @Test
    @DisplayName("reintento de lo pendiente: cierra lo que una replica anterior abrio con un aviso tardio")
    void laReplicaAnteriorAbrioConUnaTardia() {
        aplicar(true, 1);
        marcar(3);
        comoLaVersionAnterior(true, 2);
        assertThat(activo()).isTrue();
        assertThat(cuantasSinVerificar()).isPositive(); // sigue pendiente: la alarma lo ve

        assertThat(aplicar(false, 3)).isTrue();
        assertThat(activo()).isFalse();
        assertThat(columna("version_sin_aplicar")).isNull();
    }

    /** La escritura de la version anterior del servicio, que no conoce la columna de la marca. */
    private void comoLaVersionAnterior(boolean activo, long version) {
        new JdbcTemplate(ComoElServicio.dueno())
                .update(
                        """
                        UPDATE conversaciones.miembro_socio_chat SET activo = ?, version_origen = ?
                         WHERE socio_comercial_id = ? AND usuario_id = ? AND version_origen < ?
                        """,
                        activo,
                        version,
                        socio,
                        persona,
                        version);
    }

    private boolean aplicar(boolean activo, long version) {
        return replica.aplicar(socio, persona, RolDeSocio.ATENCION, activo, version, OffsetDateTime.now());
    }

    private boolean marcar(long version) {
        return replica.sinVerificar(socio, persona, version, OffsetDateTime.now());
    }

    private boolean activo() {
        return replica.rolActivo(socio, persona).isPresent();
    }

    private Long columna(String nombre) {
        var fila = new JdbcTemplate(ComoElServicio.dueno())
                .queryForMap(
                        """
                        SELECT version_origen, version_sin_aplicar FROM conversaciones.miembro_socio_chat
                         WHERE socio_comercial_id = ? AND usuario_id = ?
                        """,
                        socio,
                        persona);
        assertThat(fila).containsKey(nombre);
        return (Long) fila.get(nombre);
    }

    /** La consulta de ALR-68: solo cuantos, y su rol la puede correr. */
    private long cuantasSinVerificar() {
        var dueno = new JdbcTemplate(ComoElServicio.dueno());
        assertThat(dueno.queryForObject(
                        "SELECT has_function_privilege('rol_alarmas', 'aportes.fn_ops_accesos_sin_verificar()', 'EXECUTE')",
                        Boolean.class))
                .isTrue();
        return dueno.queryForObject("SELECT cuantos FROM aportes.fn_ops_accesos_sin_verificar()", Long.class);
    }
}
