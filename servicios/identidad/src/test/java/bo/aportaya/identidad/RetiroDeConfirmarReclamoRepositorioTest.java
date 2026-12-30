package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.ComoElServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El retiro de «confirmar reclamo» a soporte y riesgos en una base ya sembrada: el SQL real de la semilla. */
<<<<<<<< HEAD:servicios/identidad/src/test/java/bo/aportaya/identidad/RetiroDeConfirmarReclamoRepositorioTest.java
class RetiroDeConfirmarReclamoRepositorioTest {
========
class CU08RetiroDeConfirmarReclamoTest {
>>>>>>>> origin/claude/cien-roles-20261230:servicios/identidad/src/test/java/bo/aportaya/identidad/CU08RetiroDeConfirmarReclamoTest.java

    @Test
    @DisplayName(
            "rechaza retirar el permiso mientras nadie activo de Tesorería pueda confirmar; con alguien, lo retira")
    void soloSiQuedaQuienConfirme() throws SQLException, IOException {
        String retiro = bloqueDelRetiro();
        try (Connection conexion = ComoElServicio.dueno().getConnection()) {
            conexion.setAutoCommit(false);
            try {
                DSLContext base = DSL.using(conexion, SQLDialect.POSTGRES);
                base.execute("SET LOCAL search_path TO identidad");
                var fixtura = new FixturaDeIdentidad(base);
                UUID permiso =
                        fixtura.permisoDelCatalogo("RECLAMO_DE_ENTREGA_CONFIRMAR", "reclamo_entrega", "CONFIRMAR");
                UUID soporte = rol(base, "SUPPORT_MANAGER");
                UUID tesoreria = rol(base, "TESORERIA");
                dar(base, soporte, permiso);
                dar(base, tesoreria, permiso);

                // Otras pruebas dejan gente activa en la misma base: aca se la aparta, y el rollback la devuelve.
                base.execute(
                        """
                        UPDATE asignacion_rol SET revocada_en = now(), motivo_revocacion = 'Prueba'
                         WHERE revocada_en IS NULL
                           AND rol_id IN (SELECT id FROM rol WHERE codigo IN ('TESORERIA', 'FINANCE_MANAGER'))
                        """);
                base.execute(retiro);
                assertThat(loTiene(base, soporte, permiso))
                        .as("sin nadie de Tesorería")
                        .isTrue();

                UUID persona = fixtura.usuario(TelefonosDePrueba.unico());
                fixtura.asignarRol(persona, tesoreria);
                base.execute("UPDATE usuario SET estado = 'SUSPENDIDO' WHERE id = ?", persona);
                base.execute(retiro);
                assertThat(loTiene(base, soporte, permiso))
                        .as("solo alguien suspendido")
                        .isTrue();

                base.execute("UPDATE usuario SET estado = 'ACTIVO' WHERE id = ?", persona);
                base.execute(retiro);
                base.execute(retiro);
                assertThat(loTiene(base, soporte, permiso)).isFalse();
                assertThat(loTiene(base, tesoreria, permiso)).isTrue();
            } finally {
                conexion.rollback();
            }
        }
    }

    private static UUID rol(DSLContext base, String codigo) {
        base.execute(
                """
                INSERT INTO rol (id, codigo, nombre, ambito, es_sistema)
                VALUES (gen_random_uuid(), ?, ?, 'GLOBAL', false) ON CONFLICT (codigo) DO NOTHING
                """,
                codigo,
                codigo);
        return base.fetchOne("SELECT id FROM rol WHERE codigo = ?", codigo).get(0, UUID.class);
    }

    private static void dar(DSLContext base, UUID rol, UUID permiso) {
        base.execute("INSERT INTO rol_permiso (rol_id, permiso_id) VALUES (?, ?) ON CONFLICT DO NOTHING", rol, permiso);
    }

    private static boolean loTiene(DSLContext base, UUID rol, UUID permiso) {
        return base.fetchOne("SELECT 1 FROM rol_permiso WHERE rol_id = ? AND permiso_id = ?", rol, permiso) != null;
    }

    private static String bloqueDelRetiro() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isDirectory(p.resolve("infra/seeders"))) {
            p = p.getParent();
        }
        JsonNode semilla = new ObjectMapper()
                .readTree(Files.readString(p.resolve("infra/seeders/minimos/10-roles-y-permisos.json")));
        for (JsonNode bloque : semilla.get("bloques")) {
            String sql = bloque.path("sql").asText();
            if (sql.contains("DELETE FROM rol_permiso") && sql.contains("RECLAMO_DE_ENTREGA_CONFIRMAR")) {
                return sql;
            }
        }
        throw new IllegalStateException("La semilla no trae el retiro de «confirmar reclamo»");
    }
}
