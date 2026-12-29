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

/** Las guardas de la siembra contra la base sembrada: los permisos de cada cargo se leen de la base, no de una copia. */
abstract class BaseDeGuardas extends BaseDeDosPersonas {

    static final Set<String> ADMINISTRADORES = Set.of("SUPER_ADMIN", "ADMIN_PLATAFORMA");

    static String semillaDeRoles() {
        try {
            return Files.readString(Path.of("../../sql/60_semillas/10-roles-y-permisos.sql"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String bloque(String marca) {
        String sql = semillaDeRoles();
        int desde = sql.indexOf("-- GUARDA " + marca);
        return sql.substring(desde, sql.indexOf("END\n$$;", desde) + 7);
    }

    /** Deja la base como la deja la siembra antes de las guardas: nadie en esos cargos y las concesiones puestas. */
    static void comoHoy(Set<String> permisos) {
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

    static void persona(String codigoDeRol) {
        UUID rol = (UUID) columna("SELECT id FROM identidad.rol WHERE codigo = ?", codigoDeRol);
        fixtura.asignarRol(operador(), rol, operador());
    }

    /** Cargo y permiso, uno por linea. */
    static Set<String> concesiones() {
        return new TreeSet<>(semilla.fetch(
                        """
                        SELECT r.codigo || ' ' || p.codigo FROM identidad.rol_permiso rp
                          JOIN identidad.rol r ON r.id = rp.rol_id
                          JOIN identidad.permiso p ON p.id = rp.permiso_id
                         WHERE r.codigo NOT LIKE 'E13\\_%'
                        """)
                .map(f -> f.get(0, String.class)));
    }

    static Set<String> deLosAdministradores(Set<String> permisos) {
        var salida = new TreeSet<String>();
        ADMINISTRADORES.forEach(r -> permisos.forEach(p -> salida.add(r + " " + p)));
        return salida;
    }

    /**
     * Corre la guarda sin nadie, con una persona de menos en cada cargo y con todas; {@code cargos} dice cuantas
     * personas necesita cada uno. Devuelve lo que se quito y lo que se sumo.
     */
    static void probar(String marca, Map<String, Integer> cargos, Set<String> pierden, Set<String> suman) {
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

            cargos.keySet().forEach(BaseDeGuardas::persona);
            semilla.execute(bloque(marca));
            var despues = concesiones();
            semilla.execute(bloque(marca));

            assertThat(concesiones()).as("repetirla no cambia nada").isEqualTo(despues);
            assertThat(menos(antes, despues)).isEqualTo(pierden);
            assertThat(menos(despues, antes)).isEqualTo(suman);
        });
    }

    static Set<String> permisosDe(Set<String> concesiones) {
        var salida = new TreeSet<String>();
        concesiones.forEach(c -> salida.add(c.substring(c.indexOf(' ') + 1)));
        return salida;
    }

    static Set<String> menos(Set<String> a, Set<String> b) {
        var salida = new TreeSet<>(a);
        salida.removeAll(b);
        return salida;
    }
}
