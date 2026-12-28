package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Las decisiones del dueño del 2026-12-27 sobre quien hace que, contra la base sembrada: cada guarda de la semilla se
 * aplica solo si hay a quien pasarle la tarea, quita exactamente lo dicho y repetirla no cambia nada. Los permisos de
 * cada cargo se leen de la base, no de una copia.
 */
class CU08GuardaDeAdministradoresTest extends BaseDeDosPersonas {

    private static final Set<String> ADMINISTRADORES = Set.of("SUPER_ADMIN", "ADMIN_PLATAFORMA");
    private static final Set<String> A_TESORERIA =
            Set.of("INVERSIONES_PROCESAR", "OBLIGACIONES_GENERAR", "PROVEEDOR_PAGO_REGISTRAR");

    private static String semillaDeRoles() {
        try {
            return Files.readString(Path.of("../../sql/60_semillas/10-roles-y-permisos.sql"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String bloque(String marca) {
        String sql = semillaDeRoles();
        int desde = sql.indexOf("-- GUARDA " + marca);
        return sql.substring(desde, sql.indexOf("END\n$$;", desde) + 7);
    }

    /** Deja la base como la deja la siembra antes de las guardas: nadie en esos cargos y las concesiones puestas. */
    private static void comoHoy(Set<String> permisos) {
        semilla.execute("SET LOCAL search_path TO identidad, public");
        // La base de pruebas no trae la siembra de roles: se corre entera y se deshace con la transaccion.
        semilla.execute(semillaDeRoles());
        for (String rol : ADMINISTRADORES) {
            for (String permiso : permisos) {
                semilla.execute(
                        """
                        INSERT INTO rol_permiso (rol_id, permiso_id)
                        SELECT r.id, p.id FROM rol r, permiso p WHERE r.codigo = ? AND p.codigo = ?
                        ON CONFLICT DO NOTHING
                        """,
                        rol,
                        permiso);
            }
        }
        semilla.execute(
                """
                DELETE FROM rol_permiso
                 WHERE rol_id IN (SELECT id FROM rol WHERE codigo IN ('TESORERIA', 'FINANCE_MANAGER'))
                   AND permiso_id IN (SELECT id FROM permiso WHERE codigo IN ('INVERSIONES_PROCESAR',
                       'OBLIGACIONES_GENERAR', 'PROVEEDOR_PAGO_REGISTRAR', 'PAGO_SIMULAR'))
                """);
        semilla.execute(
                """
                UPDATE asignacion_rol SET revocada_en = now(), motivo_revocacion = 'prueba'
                 WHERE revocada_en IS NULL AND rol_id IN (SELECT id FROM rol WHERE codigo <> 'PARTICIPANTE')
                """);
    }

    private static void persona(String codigoDeRol) {
        UUID rol = (UUID) columna("SELECT id FROM identidad.rol WHERE codigo = ?", codigoDeRol);
        fixtura.asignarRol(operador(), rol, operador());
    }

    /** Cargo y permiso, uno por linea. */
    private static Set<String> concesiones() {
        return new TreeSet<>(semilla.fetch(
                        """
                        SELECT r.codigo || ' ' || p.codigo FROM identidad.rol_permiso rp
                          JOIN identidad.rol r ON r.id = rp.rol_id
                          JOIN identidad.permiso p ON p.id = rp.permiso_id
                         WHERE r.codigo NOT LIKE 'E13\\_%'
                        """)
                .map(f -> f.get(0, String.class)));
    }

    private static Set<String> deLosAdministradores(Set<String> permisos) {
        var salida = new TreeSet<String>();
        ADMINISTRADORES.forEach(r -> permisos.forEach(p -> salida.add(r + " " + p)));
        return salida;
    }

    /**
     * Corre la guarda sin nadie, con una persona de menos en cada cargo y con todas; {@code cargos} dice cuantas
     * personas necesita cada uno. Devuelve lo que se quito y lo que se sumo.
     */
    private static void probar(String marca, Map<String, Integer> cargos, Set<String> pierden, Set<String> suman) {
        enTransaccionQueSeDeshace(() -> {
            comoHoy(permisosDe(pierden));
            var antes = concesiones();

            semilla.execute(bloque(marca));
            assertThat(concesiones())
                    .as("sin nadie en los cargos, todo queda como hoy")
                    .isEqualTo(antes);

            cargos.forEach((rol, cuantas) -> {
                for (int i = 0; i < cuantas - 1; i++) {
                    persona(rol);
                }
            });
            semilla.execute(bloque(marca));
            assertThat(concesiones()).as("con una persona de menos, tampoco").isEqualTo(antes);

            cargos.keySet().forEach(CU08GuardaDeAdministradoresTest::persona);
            semilla.execute(bloque(marca));
            var despues = concesiones();
            semilla.execute(bloque(marca));

            assertThat(concesiones()).as("repetirla no cambia nada").isEqualTo(despues);
            assertThat(menos(antes, despues)).isEqualTo(pierden);
            assertThat(menos(despues, antes)).isEqualTo(suman);
        });
    }

    private static Set<String> permisosDe(Set<String> concesiones) {
        var salida = new TreeSet<String>();
        concesiones.forEach(c -> salida.add(c.substring(c.indexOf(' ') + 1)));
        return salida;
    }

    private static Set<String> menos(Set<String> a, Set<String> b) {
        var salida = new TreeSet<>(a);
        salida.removeAll(b);
        return salida;
    }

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
            "Dado personas en Finanzas y Contabilidad · Cuando se aplica D-2 · Entonces el tarifario lo propone Finanzas, lo decide Contabilidad y el administrador y Comercial dejan de hacerlo")
    void elTarifarioPasaAFinanzasYContabilidad() {
        var pierden = new TreeSet<>(deLosAdministradores(Set.of(
                "TARIFARIO_PUBLICAR", "TARIFARIO_PROPONER", "TARIFARIO_ADMINISTRAR", "TARIFARIO_PARAMETRO_DECIDIR")));
        pierden.addAll(Set.of("COMERCIAL TARIFARIO_ADMINISTRAR", "COMERCIAL TARIFARIO_PARAMETRO_DECIDIR"));
        var suman = new TreeSet<String>();
        Set.of("TARIFARIO_PROPONER", "TARIFARIO_ADMINISTRAR", "TARIFARIO_CONSULTAR")
                .forEach(p -> suman.add("FINANCE_MANAGER " + p));
        Set.of("TARIFARIO_PUBLICAR", "TARIFARIO_PARAMETRO_DECIDIR", "TARIFARIO_CONSULTAR")
                .forEach(p -> suman.add("CONTABILIDAD " + p));

        probar("D-2", Map.of("FINANCE_MANAGER", 1, "CONTABILIDAD", 2), pierden, suman);
    }

    @Test
    @DisplayName("Dado D-2 aplicada · Cuando se concede a mano publicar al administrador · Entonces la base lo rechaza")
    void elTarifarioNoVuelve() {
        enTransaccionQueSeDeshace(() -> {
            comoHoy(Set.of("TARIFARIO_PUBLICAR"));
            persona("FINANCE_MANAGER");
            persona("CONTABILIDAD");
            persona("CONTABILIDAD");
            semilla.execute(bloque("D-2"));

            assertThatThrownBy(
                            () -> semilla.execute(
                                    """
                            INSERT INTO identidad.rol_permiso (rol_id, permiso_id)
                            SELECT r.id, p.id FROM identidad.rol r, identidad.permiso p
                             WHERE r.codigo = 'SUPER_ADMIN' AND p.codigo = 'TARIFARIO_PUBLICAR'
                            """))
                    .hasMessageContaining("R-SEG-32");
        });
    }

    private static void aplicarD1() {
        comoHoy(Set.of("SEGURIDAD_ACCESO_RESTABLECER", "FONDO_ADMINISTRAR"));
        persona("RESPONSABLE_SEGURIDAD");
        persona("RESPONSABLE_SEGURIDAD");
        persona("TESORERIA");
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
