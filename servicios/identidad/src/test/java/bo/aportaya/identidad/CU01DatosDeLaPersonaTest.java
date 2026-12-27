package bo.aportaya.identidad;

import static bo.aportaya.identidad.generado.Tables.USUARIO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario.EntradaRegistro;
import bo.aportaya.identidad.dominio.CanalDeVerificacion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-01 / R-SEG-31 contra PostgreSQL real: el servidor rechaza sin escribir nada, y la base tambien por su cuenta. */
class CU01DatosDeLaPersonaTest extends BaseDeCU01 {

    private static final LocalDate HOY = Reloj.delSistema().hoy();

    private EntradaRegistro alta(String telefono, String nombres, String apellidos, LocalDate fecha) {
        return new EntradaRegistro(
                telefono,
                nombres,
                apellidos,
                fecha,
                null,
                CanalDeVerificacion.SMS,
                null,
                null,
                null,
                "clave-de-prueba-2026".toCharArray(),
                List.of(UUID.randomUUID()),
                true,
                "127.0.0.1",
                "prueba");
    }

    private void rechazada(String nombres, String apellidos, LocalDate fecha, String codigo) {
        String telefono = TelefonosDePrueba.unico();
        assertThatThrownBy(() -> transaccion.execute(
                        e -> registrarUsuario.ejecutar(alta(telefono, nombres, apellidos, fecha), contexto())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo(codigo));
        assertThat(siembra.fetchCount(USUARIO, USUARIO.TELEFONO_E164.eq(telefono)))
                .isZero();
    }

    @Test
    @DisplayName("rechaza · menor, fecha imposible o nombre vacio: no se crea nada")
    void elServidorRechaza() {
        rechazada("Ana", "Quispe", HOY.minusYears(18).plusDays(1), "AP-CU01-18");
        rechazada("Ana", "Quispe", HOY.plusDays(1), "AP-CU01-17");
        rechazada("Ana", "Quispe", HOY.minusYears(121), "AP-CU01-17");
        rechazada("  ", "Quispe", LocalDate.of(1990, 1, 1), "AP-CU01-19");
        rechazada("Ana", "\u200b\u200b", LocalDate.of(1990, 1, 1), "AP-CU01-19");
    }

    @Test
    @DisplayName("rechaza · quien cumple 18 hoy si entra, y su nombre se guarda limpio")
    void cumpleHoy() {
        String telefono = TelefonosDePrueba.unico();
        transaccion.execute(e -> registrarUsuario.ejecutar(
                alta(telefono, "  Ana\u00a0 Maria ", " Quispe ", HOY.minusYears(18)), contexto()));
        var fila = siembra.selectFrom(USUARIO)
                .where(USUARIO.TELEFONO_E164.eq(telefono))
                .fetchOne();
        assertThat(fila.getNombres() + "|" + fila.getApellidos()).isEqualTo("Ana Maria|Quispe");
        assertThat(fila.getFechaNacimiento()).isEqualTo(HOY.minusYears(18));
    }

    private void insertar(UUID id, String nombres, String apellidos, LocalDate fecha) {
        insertar(siembra, id, nombres, apellidos, fecha);
    }

    private static void insertar(DSLContext base, UUID id, String nombres, String apellidos, LocalDate fecha) {
        base.execute(
                """
                INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164,
                    fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                VALUES (?, ?, ?, ?, ?, ?, 'ACTIVO', 'NINGUNO', 'es', 'America/La_Paz', now())
                """,
                id,
                "T-" + id.toString().substring(0, 8),
                nombres,
                apellidos,
                TelefonosDePrueba.unico(),
                fecha);
    }

    @Test
    @DisplayName("rechaza · la base, sin pasar por la aplicacion")
    void laBaseRechaza() {
        LocalDate adulta = LocalDate.of(1990, 1, 1);
        assertThatThrownBy(() -> insertar(
                        UUID.randomUUID(), "Ana", "Quispe", HOY.minusYears(18).plusDays(1)))
                .hasMessageContaining("R-SEG-31");
        assertThatThrownBy(() -> insertar(UUID.randomUUID(), "Ana", "Quispe", HOY.plusDays(1)))
                .hasMessageContaining("R-SEG-31");
        assertThatThrownBy(() -> insertar(UUID.randomUUID(), "Ana", "Quispe", LocalDate.of(1800, 1, 1)))
                .hasMessageContaining("R-SEG-31");
        assertThatThrownBy(() -> insertar(UUID.randomUUID(), " ", "Quispe", adulta))
                .hasMessageContaining("R-SEG-31");
        assertThatThrownBy(() -> insertar(UUID.randomUUID(), "Ana", "...", adulta))
                .hasMessageContaining("R-SEG-31");
        assertThatCode(() -> insertar(UUID.randomUUID(), "Ñandú", "Quispe", HOY.minusYears(18)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("rechaza · una cuenta vieja mal cargada se sigue usando, pero no puede cambiar a otra fecha de menor")
    void laCuentaVieja() {
        transaccion.executeWithoutResult(e -> {
            // Lo que se prueba es la regla de la base: preparar la cuenta vieja apaga un trigger, cosa del dueno de la
            // tabla.
            var dueno = TransaccionesDePrueba.comoDueno(siembra);
            UUID vieja = UUID.randomUUID();
            // Como quedo antes de R-SEG-31: el trigger no estaba. DDL dentro de la transaccion que se deshace.
            dueno.execute("ALTER TABLE identidad.usuario DISABLE TRIGGER tg_datos_de_la_persona");
            insertar(dueno, vieja, "Ana", "Quispe", HOY.minusYears(15));
            dueno.execute("ALTER TABLE identidad.usuario ENABLE TRIGGER tg_datos_de_la_persona");

            assertThat(dueno.execute(
                            """
                            UPDATE identidad.usuario SET estado = 'SUSPENDIDO', nombres = nombres,
                                fecha_nacimiento = fecha_nacimiento
                            WHERE id = ?
                            """,
                            vieja))
                    .isEqualTo(1);
            assertThat(dueno.execute(
                            "UPDATE identidad.usuario SET fecha_nacimiento = ? WHERE id = ?",
                            HOY.minusYears(30),
                            vieja))
                    .isEqualTo(1);
            assertThatThrownBy(() -> dueno.execute(
                            "UPDATE identidad.usuario SET fecha_nacimiento = ? WHERE id = ?",
                            HOY.minusYears(16),
                            vieja))
                    .hasMessageContaining("R-SEG-31");
            e.setRollbackOnly();
        });
    }

    @Test
    @DisplayName(
            "rechaza · nada: una cuenta vieja menor, con fecha futura, sin fecha o sin nombre admite cualquier otro cambio")
    void laCuentaViejaNoSeTraba() {
        transaccion.executeWithoutResult(e -> {
            var dueno = TransaccionesDePrueba.comoDueno(siembra);
            // Datos que ya estaban antes de las dos reglas (R-SEG-18 y R-SEG-31).
            dueno.execute("ALTER TABLE identidad.usuario DISABLE TRIGGER tg_datos_de_la_persona");
            dueno.execute("ALTER TABLE identidad.usuario DISABLE TRIGGER tg_fecha_nacimiento_obligatoria");
            var viejas = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
            insertar(dueno, viejas.get(0), "Ana", "Quispe", HOY.minusYears(15));
            insertar(dueno, viejas.get(1), "Ana", "Quispe", HOY.plusYears(1));
            insertar(dueno, viejas.get(2), "Ana", "Quispe", null);
            insertar(dueno, viejas.get(3), " ", "...", LocalDate.of(1990, 1, 1));
            dueno.execute("ALTER TABLE identidad.usuario ENABLE TRIGGER tg_datos_de_la_persona");
            dueno.execute("ALTER TABLE identidad.usuario ENABLE TRIGGER tg_fecha_nacimiento_obligatoria");
            dueno.execute("SET CONSTRAINTS ALL IMMEDIATE");

            for (UUID vieja : viejas) {
                // Correo, telefono, bloqueo, conocimiento del cliente, ingreso y baja: todo lo que no es el dato mal
                // cargado.
                assertThat(dueno.execute(
                                """
                                UPDATE identidad.usuario
                                   SET correo = ?, correo_verificado_en = now(), telefono_e164 = ?, estado = 'SUSPENDIDO',
                                       nivel_kyc = 'NINGUNO', ultimo_acceso_en = now(), version = version + 1
                                 WHERE id = ?
                                """,
                                vieja + "@ejemplo.test",
                                TelefonosDePrueba.unico(),
                                vieja))
                        .isEqualTo(1);
                // La clave vive en otra tabla: se crea y se cambia igual.
                dueno.execute(
                        """
                        INSERT INTO identidad.credencial_acceso
                            (id, usuario_id, hash_contrasena, algoritmo, parametros_kdf, requiere_cambio, cambiada_en)
                        VALUES (gen_random_uuid(), ?, 'hash-sintetico', 'ARGON2ID', '{}'::jsonb, false, now())
                        """,
                        vieja);
                assertThat(dueno.execute(
                                "UPDATE identidad.credencial_acceso SET hash_contrasena = 'otro', cambiada_en = now() WHERE usuario_id = ?",
                                vieja))
                        .isEqualTo(1);
                // Y el dato malo se corrige.
                assertThat(dueno.execute(
                                "UPDATE identidad.usuario SET nombres = 'Ana', apellidos = 'Quispe', fecha_nacimiento = ? WHERE id = ?",
                                HOY.minusYears(30),
                                vieja))
                        .isEqualTo(1);
            }
            e.setRollbackOnly();
        });
    }

    @Test
    @DisplayName("rechaza · la base reconoce letras de cualquier alfabeto, sin depender del idioma con que se creo")
    void letrasDeCualquierAlfabeto() {
        for (String nombre : List.of("Ññ", "李明", "Юрий", "Ó", "عمر")) {
            assertThatCode(() -> insertar(UUID.randomUUID(), nombre, nombre, LocalDate.of(1990, 1, 1)))
                    .as(nombre)
                    .doesNotThrowAnyException();
        }
        for (String vacio : List.of("", " ", "\u00a0", "\u200b", "123", "¿?", "-.'")) {
            assertThatThrownBy(() -> insertar(UUID.randomUUID(), vacio, "Quispe", LocalDate.of(1990, 1, 1)))
                    .as("«%s»", vacio)
                    .hasMessageContaining("R-SEG-31");
        }
        // Las clases POSIX dependen del idioma de la base: aca darian verde y en la desplegada (--locale=C) no.
        assertThat(
                        siembra.fetchValue(
                                "SELECT count(*)::int FROM pg_proc WHERE proname = 'fn_seg_datos_de_la_persona' AND prosrc ~ '!~ *''\\[\\[:'"))
                .isEqualTo(0);
    }
}
