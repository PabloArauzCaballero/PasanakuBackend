package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R10-14 (REV-10, 2.ª pasada) · las cuentas que el PROPIO titular marco VERIFICADA antes del arreglo de R10-02 no
 * pueden seguir cobrando. Base CON historia: la prueba recrea la fila heredada (VERIFICADA, metodo autodeclarado, sin
 * referencia de verificador, fuera de enfriamiento) quitando por un momento el CHECK nuevo —como estaba la base antes
 * de aplicar— y corre la correccion GENERADA ({@code sql/15_infra/correccion_r1014_cuentas_autodeclaradas.sql}), la
 * misma que corre {@code aplicar.sql}. Rol real {@code svc_entregas} para emitir.
 */
class CU28CuentaHeredadaTest extends EscenarioDeDesembolso {

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_entregas");
            return acto.get();
        });
    }

    private static String correccion() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isDirectory(p.resolve("sql/15_infra"))) {
            p = p.getParent();
        }
        assertThat(p).as("raiz del repositorio").isNotNull();
        return Files.readString(
                p.resolve("sql/15_infra/correccion_r1014_cuentas_autodeclaradas.sql"), StandardCharsets.UTF_8);
    }

    private int contar(String sql, UUID id) {
        return dslFixtura.fetchOne(sql, id).get(0, Integer.class);
    }

    /** Deja la cuenta como la dejaba CU-18 antes de R10-02: VERIFICADA por su titular, sin verificador. */
    private void comoAntesDelArreglo(UUID cuentaId) {
        dslFixtura.execute(
                "ALTER TABLE entregas.cuenta_bancaria_beneficiario DROP CONSTRAINT ck_cuenta_benef_verificada_ref");
        try {
            dslFixtura.execute(
                    """
                    UPDATE entregas.cuenta_bancaria_beneficiario
                       SET metodo_verificacion = 'DECLARACION_TITULAR', verificacion_ref = NULL,
                           verificada_en = now() - interval '40 days', bloqueada_hasta = now() - interval '39 days'
                     WHERE id = ?""",
                    cuentaId);
            assertThat(contar(
                            """
                            SELECT count(*)::int FROM entregas.cuenta_bancaria_beneficiario
                             WHERE id = ? AND estado_verificacion = 'VERIFICADA' AND verificacion_ref IS NULL""",
                            cuentaId))
                    .as("ANTES: una cuenta VERIFICADA autodeclarada")
                    .isEqualTo(1);
            dslFixtura.execute(correccion());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            dslFixtura.execute(
                    """
                    ALTER TABLE entregas.cuenta_bancaria_beneficiario
                      ADD CONSTRAINT ck_cuenta_benef_verificada_ref CHECK (
                            estado_verificacion <> 'VERIFICADA' OR verificacion_ref IS NOT NULL)""");
        }
    }

    private int rastros(UUID cuentaId) {
        return contar(
                """
                SELECT count(*)::int FROM comun.bitacora_evento
                 WHERE entidad = 'cuenta_bancaria_beneficiario' AND entidad_id = ? AND origen = 'MIGRACION'
                   AND accion = 'CAMBIO_ESTADO' AND motivo LIKE 'R10-14:%'""",
                cuentaId);
    }

    @Test
    @DisplayName(
            "rls · INVALIDO · R10-14: la cuenta autodeclarada de antes vuelve a PENDIENTE con su rastro y ya no cobra")
    void heredadaNoCobra() throws IOException {
        Caso c = caso(true, true);
        comoAntesDelArreglo(c.cuentaId());

        assertThat(dslFixtura.fetchValue(
                        "SELECT estado_verificacion FROM entregas.cuenta_bancaria_beneficiario WHERE id = ?",
                        c.cuentaId()))
                .isEqualTo("PENDIENTE");
        assertThat(rastros(c.cuentaId())).isEqualTo(1);

        ContextoSesion tesoreria = ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        assertThatThrownBy(() -> comoServicio(() -> desembolsoCU.emitir(orden(c, "r1014-a"), tesoreria)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU28-02"));
        assertThat(contar("SELECT count(*)::int FROM entregas.orden_desembolso WHERE entrega_id = ?", c.entregaId()))
                .isZero();

        dslFixtura.execute(correccion());
        assertThat(rastros(c.cuentaId())).as("segunda corrida: 0 filas").isEqualTo(1);
    }

    @Test
    @DisplayName("rls · INVALIDO · R10-14: la base no acepta VERIFICADA sin referencia del verificador, con ningun rol")
    void sinReferenciaLaBaseRechaza() {
        Caso c = caso(true, true);

        // Con la conexion de la fixtura (sin RLS que esconda la fila): el CHECK vale para cualquier rol.
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE entregas.cuenta_bancaria_beneficiario SET verificacion_ref = NULL WHERE id = ?",
                        c.cuentaId()))
                .hasMessageContaining("ck_cuenta_benef_verificada_ref");
    }
}
