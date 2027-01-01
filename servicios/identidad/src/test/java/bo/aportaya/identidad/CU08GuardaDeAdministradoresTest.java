package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Las decisiones del dueño del 2026-12-27 sobre quien hace que, contra la base sembrada: cada guarda de la semilla se
 * aplica solo si hay a quien pasarle la tarea, quita exactamente lo dicho y repetirla no cambia nada. Los permisos de
 * cada cargo se leen de la base, no de una copia.
 */
class CU08GuardaDeAdministradoresTest extends BaseDeGuardas {

    private static final Set<String> A_TESORERIA =
            Set.of("INVERSIONES_PROCESAR", "OBLIGACIONES_GENERAR", "PROVEEDOR_PAGO_REGISTRAR");

    @Test
    @DisplayName(
            "Dado personas en los cargos que reciben · Cuando se aplica D-1 · Entonces el administrador general no mueve plata ni restablece claves y sus tareas pasan a Tesoreria")
    void elAdministradorNoMuevePlataNiRestablece() {
        var suman = new TreeSet<String>();
        A_TESORERIA.forEach(p -> suman.add("TESORERIA " + p));
        suman.add("TESORERIA PAGO_SIMULAR");
        A_TESORERIA.forEach(p -> suman.add("FINANCE_MANAGER " + p));
        var pierden = new TreeSet<>(A_TESORERIA);
        pierden.addAll(Set.of(
                "SEGURIDAD_ACCESO_RESTABLECER",
                "SEGURIDAD_FACTOR_REINSCRIBIR",
                "FONDO_ADMINISTRAR",
                "INVERSION_OPERAR",
                "PAGO_SIMULAR"));

        probar("D-1", Map.of("RESPONSABLE_SEGURIDAD", 2, "TESORERIA", 1), deLosAdministradores(pierden), suman);
    }

    @Test
    @DisplayName(
            "Dado D-1 aplicada · Cuando la penultima persona que da accesos pierde el cargo sin relevo · Entonces se rechaza")
    void laPenultimaQueDaAccesosNoSale() {
        enTransaccionQueSeDeshace(() -> {
            aplicarD1();

            assertThatThrownBy(() -> revocar("INTERNAL_IDENTITY_ADMIN", 1)).hasMessageContaining("R-SEG-33");
        });
    }

    @Test
    @DisplayName(
            "Dado una persona fija y otra con vencimiento en Seguridad · Cuando se siembra · Entonces D-1 no se aplica y todo queda como estaba")
    void unaPersonaConVencimientoNoCuentaComoRelevo() {
        enTransaccionQueSeDeshace(() -> {
            comoHoy(Set.of("SEGURIDAD_ACCESO_RESTABLECER", "FONDO_ADMINISTRAR"));
            persona("RESPONSABLE_SEGURIDAD");
            persona("RESPONSABLE_SEGURIDAD");
            persona("TESORERIA");
            semilla.execute(
                    """
                    UPDATE asignacion_rol SET vigente_hasta = now() + interval '30 days'
                     WHERE id = (SELECT a.id FROM asignacion_rol a JOIN rol r ON r.id = a.rol_id
                                  WHERE r.codigo = 'RESPONSABLE_SEGURIDAD' AND a.revocada_en IS NULL LIMIT 1)
                    """);
            var antes = concesiones();

            semilla.execute(bloque("D-1"));

            assertThat(concesiones()).isEqualTo(antes);
            assertThat(columna("SELECT count(*)::int FROM identidad.decision_de_acceso WHERE codigo = 'D-1'"))
                    .isEqualTo(0);
        });
    }

    private static void aplicarD1() {
        comoHoy(Set.of("SEGURIDAD_ACCESO_RESTABLECER", "FONDO_ADMINISTRAR"));
        persona("RESPONSABLE_SEGURIDAD");
        persona("RESPONSABLE_SEGURIDAD");
        persona("TESORERIA");
        persona("INTERNAL_IDENTITY_ADMIN");
        persona("INTERNAL_IDENTITY_ADMIN");
        semilla.execute(bloque("D-1"));
    }

    /** Lo que hace la siembra al volver a correr: repone las concesiones declaradas y vuelve a correr la guarda. */
    private static void sembrarOtraVez() {
        semilla.execute("SET LOCAL aportaya.semilla = 'si'");
        ADMINISTRADORES.forEach(rol -> semilla.execute(
                """
                INSERT INTO rol_permiso (rol_id, permiso_id)
                SELECT r.id, p.id FROM rol r, permiso p WHERE r.codigo = ? AND p.codigo = 'FONDO_ADMINISTRAR'
                ON CONFLICT DO NOTHING
                """,
                rol));
        semilla.execute(bloque("D-1"));
    }

    private static int revocar(String codigoDeRol, int cuantas) {
        return semilla.execute(
                """
                UPDATE asignacion_rol SET revocada_en = now(), motivo_revocacion = 'prueba'
                 WHERE id IN (SELECT a.id FROM asignacion_rol a JOIN rol r ON r.id = a.rol_id
                               WHERE r.codigo = ? AND a.revocada_en IS NULL LIMIT ?)
                """,
                codigoDeRol,
                cuantas);
    }

    @Test
    @DisplayName(
            "Dado D-1 aplicada · Cuando se va quien recibio la tarea y se siembra otra vez · Entonces el administrador sigue sin ella")
    void aplicadaNoSeDevuelve() {
        enTransaccionQueSeDeshace(() -> {
            aplicarD1();
            revocar("TESORERIA", 1);

            sembrarOtraVez();

            assertThat(concesiones())
                    .doesNotContain("SUPER_ADMIN FONDO_ADMINISTRAR", "ADMIN_PLATAFORMA FONDO_ADMINISTRAR");
            assertThat(columna("SELECT cuantos FROM aportes.fn_ops_cargos_bajo_minimo()"))
                    .isEqualTo(1);
        });
    }

    @Test
    @DisplayName("Dado D-1 aplicada · Cuando se concede la tarea a mano al administrador · Entonces la base lo rechaza")
    void aplicadaNoSeConcedeAMano() {
        enTransaccionQueSeDeshace(() -> {
            aplicarD1();

            assertThatThrownBy(
                            () -> semilla.execute(
                                    """
                            INSERT INTO identidad.rol_permiso (rol_id, permiso_id)
                            SELECT r.id, p.id FROM identidad.rol r, identidad.permiso p
                             WHERE r.codigo = 'SUPER_ADMIN' AND p.codigo = 'SEGURIDAD_ACCESO_RESTABLECER'
                            """))
                    .hasMessageContaining("R-SEG-32");
        });
    }

    @Test
    @DisplayName(
            "Dado D-1 aplicada · Cuando la penultima persona de Seguridad pierde el cargo o se suspende sin relevo · Entonces se rechaza")
    void laPenultimaDeSeguridadNoSale() {
        enTransaccionQueSeDeshace(() -> {
            aplicarD1();

            assertThatThrownBy(() -> revocar("RESPONSABLE_SEGURIDAD", 1)).hasMessageContaining("R-SEG-33");
        });
        enTransaccionQueSeDeshace(() -> {
            aplicarD1();

            assertThatThrownBy(() -> deSeguridad("UPDATE identidad.usuario SET estado = 'SUSPENDIDO'"))
                    .hasMessageContaining("R-SEG-33");
        });
        enTransaccionQueSeDeshace(() -> {
            aplicarD1();

            assertThatThrownBy(
                            () -> semilla.execute(
                                    """
                            UPDATE asignacion_rol SET vigente_hasta = now() + interval '1 day'
                             WHERE rol_id = (SELECT id FROM rol WHERE codigo = 'RESPONSABLE_SEGURIDAD')
                            """))
                    .hasMessageContaining("R-SEG-33");
        });
    }

    @Test
    @DisplayName(
            "Dado D-1 aplicada · Cuando hay relevo nombrado o se contiene una cuenta comprometida · Entonces no se bloquea")
    void conRelevoSaleYContenerNoSeBloquea() {
        enTransaccionQueSeDeshace(() -> {
            aplicarD1();
            persona("RESPONSABLE_SEGURIDAD");

            assertThat(revocar("RESPONSABLE_SEGURIDAD", 1)).isEqualTo(1);
            assertThat(deSeguridad("UPDATE identidad.usuario SET estado = 'BLOQUEADO_SEGURIDAD'"))
                    .isEqualTo(1);
            assertThat(columna("SELECT cuantos FROM aportes.fn_ops_cargos_bajo_minimo()"))
                    .isEqualTo(1);
        });
    }

    private static int deSeguridad(String cambio) {
        return semilla.execute(
                cambio
                        + """
                 WHERE id = (SELECT a.usuario_id FROM identidad.asignacion_rol a
                              JOIN identidad.rol r ON r.id = a.rol_id
                             WHERE r.codigo = 'RESPONSABLE_SEGURIDAD' AND a.revocada_en IS NULL LIMIT 1)
                """);
    }
}
