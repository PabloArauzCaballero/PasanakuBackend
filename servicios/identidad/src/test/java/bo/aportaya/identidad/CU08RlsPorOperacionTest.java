package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F1.L4.M08 · politicas de fila por operacion: el titular LEE y no ESCRIBE sus roles, su KYC, su reputacion, su perfil,
 * su factor y sus tokens. Con el ROL REAL del servicio (RLS forzada) y {@code app.rol=PARTICIPANTE}: un caso por tabla
 * (lectura permitida, escritura rechazada). Datos sinteticos.
 */
class CU08RlsPorOperacionTest {

    private static DSLContext dsl;
    private static TransactionTemplate transaccion;
    private static FixturaDeIdentidad fixtura;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        fixtura = new FixturaDeIdentidad(dsl);
    }

    private static final java.util.List<String> TELEFONOS = new java.util.concurrent.CopyOnWriteArrayList<>();

    private static String telefono() {
        String t = "+5917" + ThreadLocalRandom.current().nextInt(1_000_000, 9_999_999);
        TELEFONOS.add(t);
        return t;
    }

    /**
     * El cupo del piloto (100 personas por contenedor compartido, AP-CU01-14) lo comparten TODAS las clases de la corrida:
     * lo que esta clase crea se da de baja al terminar para no quitarle plaza a las pruebas del alta.
     */
    @org.junit.jupiter.api.AfterAll
    static void liberarElCupo() {
        for (String t : TELEFONOS) {
            dsl.execute("UPDATE identidad.usuario SET estado = 'ELIMINADO' WHERE telefono_e164 = ?", t);
        }
        dsl.execute("UPDATE identidad.usuario SET estado = 'ELIMINADO' WHERE id = ?", fixtura.otorgante());
    }

    /** Lo que el servicio ejecuta como sesion de PARTICIPANTE: devuelve filas leidas y filas tocadas por la escritura. */
    private record Resultado(int leidas, int escritas) {}

    private Resultado comoParticipante(
            String rolDeBase, UUID titular, String lectura, String escritura, Object... otros) {
        return transaccion.execute(estado -> {
            dsl.execute("SET LOCAL ROLE " + rolDeBase);
            dsl.fetch(
                    "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', 'PARTICIPANTE', true)",
                    titular.toString());
            int leidas = dsl.fetchValue(lectura, titular) instanceof Number n ? n.intValue() : -1;
            Object[] params = new Object[1 + otros.length];
            params[0] = titular;
            System.arraycopy(otros, 0, params, 1, otros.length);
            int escritas = dsl.execute(escritura, params);
            return new Resultado(leidas, escritas);
        });
    }

    @ParameterizedTest(name = "{0}: el titular lee su fila y su UPDATE no toca ninguna")
    @CsvSource(
            delimiter = '|',
            value = {
                "asignacion_rol|svc_identidad|SELECT count(*)::int FROM identidad.asignacion_rol WHERE usuario_id = ?|UPDATE identidad.asignacion_rol SET motivo_revocacion = 'quitarme' WHERE usuario_id = ?",
                "reputacion_usuario|svc_identidad|SELECT count(*)::int FROM identidad.reputacion_usuario WHERE usuario_id = ?|UPDATE identidad.reputacion_usuario SET puntaje = 100 WHERE usuario_id = ?",
                "perfil_financiero|svc_identidad|SELECT count(*)::int FROM identidad.perfil_financiero WHERE usuario_id = ?|UPDATE identidad.perfil_financiero SET ocupacion = 'otra' WHERE usuario_id = ?",
                "factor_mfa|svc_identidad|SELECT count(*)::int FROM identidad.factor_mfa WHERE usuario_id = ?|UPDATE identidad.factor_mfa SET activo = false WHERE usuario_id = ?",
                "token_verificacion|svc_identidad|SELECT count(*)::int FROM identidad.token_verificacion WHERE usuario_id = ?|UPDATE identidad.token_verificacion SET estado = 'EMITIDO' WHERE usuario_id = ?",
                "verificacion_kyc|svc_kyc|SELECT count(*)::int FROM kyc.verificacion_kyc WHERE usuario_id = ?|UPDATE kyc.verificacion_kyc SET estado = 'APROBADA' WHERE usuario_id = ?",
            })
    void lecturaPermitidaYEscrituraRechazada(String tabla, String rol, String lectura, String escritura) {
        UUID titular = fixtura.usuario(telefono());
        sembrarFila(tabla, titular);

        Resultado r = comoParticipante(rol, titular, lectura, escritura);

        assertThat(r.leidas()).as("lee su fila de %s", tabla).isEqualTo(1);
        assertThat(r.escritas()).as("filas que su UPDATE toca en %s", tabla).isZero();
    }

    @Test
    @DisplayName(
            "Dado un participante con su verificacion KYC · Cuando intenta aprobarsela o insertar una aprobada · Entonces la politica de fila lo rechaza")
    void elParticipanteNoSeApruebaElKyc() {
        UUID titular = fixtura.usuario(telefono());
        sembrarFila("verificacion_kyc", titular);

        assertThatThrownBy(
                        () -> comoParticipante(
                                "svc_kyc",
                                titular,
                                "SELECT 1",
                                """
                        INSERT INTO kyc.verificacion_kyc (usuario_id, nivel_solicitado, estado, iniciada_en)
                        VALUES (?, 'BASICO', 'APROBADA', now())
                        """))
                .hasMessageContaining("row-level security");
    }

    @Test
    @DisplayName("Dado un participante · Cuando intenta asignarse un rol · Entonces la politica de fila lo rechaza")
    void elParticipanteNoSeAsignaUnRol() {
        UUID titular = fixtura.usuario(telefono());
        UUID rol = fixtura.rolGlobal("RLS" + ThreadLocalRandom.current().nextInt(100000, 999999));
        UUID otorgante = fixtura.otorgante();

        assertThatThrownBy(() -> comoParticipante(
                        "svc_identidad",
                        titular,
                        "SELECT 1",
                        """
                        INSERT INTO identidad.asignacion_rol (usuario_id, rol_id, ambito, otorgada_por, otorgada_en)
                        VALUES (?, ?, 'GLOBAL', ?, now())
                        """,
                        rol,
                        otorgante))
                .hasMessageContaining("row-level security");
    }

    @Test
    @DisplayName(
            "Dado un participante · Cuando edita su idioma · Entonces se guarda · Y cuando intenta cambiar su nivel KYC o su estado · Entonces la base lo rechaza (R-SEG-20)")
    void elTitularNoSeSubeElNivelKyc() {
        UUID titular = fixtura.usuario(telefono());

        Resultado idioma = comoParticipante(
                "svc_identidad",
                titular,
                "SELECT count(*)::int FROM identidad.usuario WHERE id = ?",
                "UPDATE identidad.usuario SET idioma = 'en' WHERE id = ?");
        assertThat(idioma.leidas()).isEqualTo(1);
        assertThat(idioma.escritas()).isEqualTo(1);

        assertThatThrownBy(() -> comoParticipante(
                        "svc_identidad",
                        titular,
                        "SELECT 1",
                        "UPDATE identidad.usuario SET nivel_kyc = 'COMPLETO' WHERE id = ?"))
                .hasMessageContaining("R-SEG-20");
        assertThatThrownBy(() -> comoParticipante(
                        "svc_identidad",
                        titular,
                        "SELECT 1",
                        "UPDATE identidad.usuario SET estado = 'SUSPENDIDO' WHERE id = ?"))
                .hasMessageContaining("R-SEG-20");
    }

    @Test
    @DisplayName("Dado el sistema · Cuando actualiza el nivel KYC de un usuario · Entonces la base lo permite")
    void elSistemaSiEscribe() {
        UUID titular = fixtura.usuario(telefono());

        int tocadas = transaccion.execute(estado -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            dsl.fetch(
                    "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', 'sistema', true)",
                    titular.toString());
            return dsl.execute("UPDATE identidad.usuario SET nivel_kyc = 'INTERMEDIO' WHERE id = ?", titular);
        });

        assertThat(tocadas).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dadas las tablas de lectura por titular · Cuando se consultan sus politicas · Entonces hay una politica por operacion y la de escritura no admite al titular")
    void politicasSeparadasPorOperacion() {
        List<String> tablas = List.of(
                "asignacion_rol",
                "verificacion_kyc",
                "reputacion_usuario",
                "perfil_financiero",
                "factor_mfa",
                "token_verificacion",
                "aceptacion_contrato",
                "usuario");
        for (String tabla : tablas) {
            List<String> politicas = dsl.fetch(
                            """
                            SELECT polname || ':' || polcmd::text FROM pg_policy
                             WHERE polrelid IN (SELECT oid FROM pg_class WHERE relname = ?)
                               AND polname LIKE 'pol_%_titular%'
                            """,
                            tabla)
                    .getValues(0, String.class);
            assertThat(politicas)
                    .as("politicas del titular en %s", tabla)
                    .contains("pol_" + tabla + "_titular_sel:r", "pol_" + tabla + "_titular_upd:w")
                    .doesNotContain("pol_" + tabla + "_titular:*");
            String condicionDeEscritura = dsl.fetchValue(
                            """
                            SELECT pg_get_expr(polqual, polrelid) FROM pg_policy
                             WHERE polname = ? AND polrelid IN (SELECT oid FROM pg_class WHERE relname = ?)
                            """,
                            "pol_" + tabla + "_titular_upd",
                            tabla)
                    .toString();
            if (!tabla.equals("usuario")) {
                assertThat(condicionDeEscritura).as("UPDATE de %s", tabla).doesNotContain("usuario_id");
            }
        }
    }

    private void sembrarFila(String tabla, UUID titular) {
        switch (tabla) {
            case "asignacion_rol" ->
                fixtura.asignarRol(
                        titular,
                        fixtura.rolGlobal("RLS" + ThreadLocalRandom.current().nextInt(100000, 999999)),
                        fixtura.otorgante());
            case "reputacion_usuario" ->
                dsl.execute(
                        """
                        INSERT INTO identidad.reputacion_usuario
                            (usuario_id, puntaje, indice_puntualidad, obligaciones_cumplidas, obligaciones_en_mora,
                             incumplimientos_graves, grupos_completados, version_modelo, calculado_en)
                        VALUES (?, 50, 50, 0, 0, 0, 0, 'v1', now())
                        """,
                        titular);
            case "perfil_financiero" ->
                dsl.execute(
                        """
                        INSERT INTO identidad.perfil_financiero
                            (usuario_id, ocupacion, ingreso_mensual_declarado, capacidad_aporte_declarada,
                             fuente_ingresos, actualizado_en)
                        VALUES (?, 'comerciante', 1000, 100, 'negocio', now())
                        """,
                        titular);
            case "factor_mfa" -> fixtura.factor(titular, "TOTP", true, true);
            case "token_verificacion" ->
                fixtura.correoConfirmadoEnAlta(titular, "rls" + titular + "@example.com", "h".repeat(8));
            case "verificacion_kyc" ->
                dsl.execute(
                        """
                        INSERT INTO kyc.verificacion_kyc (usuario_id, nivel_solicitado, estado, iniciada_en)
                        VALUES (?, 'BASICO', 'PENDIENTE', now())
                        """,
                        titular);
            default -> throw new IllegalArgumentException(tabla);
        }
    }
}
