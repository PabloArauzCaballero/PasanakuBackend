package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU08AsignarRol;
import bo.aportaya.identidad.aplicacion.ExcepcionesDeSegregacion;
import bo.aportaya.identidad.aplicacion.ExcepcionesDeSegregacion.Pedido;
import bo.aportaya.identidad.aplicacion.ReglasDeGobierno;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.ExcepcionesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** H1.S2.M4 (ADR-095) · la excepcion temporal de segregacion, con segunda persona, contra la base real. */
class CU08ExcepcionTemporalTest extends BaseDeDosPersonas {

    private static ExcepcionesDeSegregacion excepciones;

    @BeforeAll
    static void armarExcepciones() {
        Datos datos = new Datos(dsl);
        var aviso = Avisos.deIdentidad();
        excepciones = new ExcepcionesDeSegregacion(
                datos,
                accesos,
                new ExcepcionesRepositorio(),
                new CU08AsignarRol(datos, accesos, new AccesoRepositorio(), aviso, Reloj.delSistema()),
                new ReglasDeGobierno(DOBLE_DE_STEP_UP, datos),
                aviso,
                Reloj.delSistema());
    }

    /** Quien ya tiene un rol, y el segundo rol que con el completa un par. */
    private record Caso(UUID persona, UUID segundoRol) {}

    private static Caso caso(boolean admite) {
        UUID uno = fixtura.permiso("E13_" + SufijoUnico.nuevo(), "prueba", "VER", false);
        UUID otro = fixtura.permiso("E13_" + SufijoUnico.nuevo(), "prueba", "VER", false);
        semilla.execute(
                """
                    INSERT INTO identidad.par_incompatible (permiso_a_id, permiso_b_id, motivo, admite_excepcion) VALUES (LEAST(?::uuid, ?::uuid), GREATEST(?::uuid, ?::uuid), 'prueba', ?)
                    """,
                uno,
                otro,
                uno,
                otro,
                admite);
        UUID primero = fixtura.rolGlobal("E13_" + SufijoUnico.nuevo());
        fixtura.darPermisoAlRol(primero, uno);
        UUID segundo = fixtura.rolGlobal("E13_" + SufijoUnico.nuevo());
        fixtura.darPermisoAlRol(segundo, otro);
        UUID persona = operador();
        fixtura.asignarRol(persona, primero, operador());
        return new Caso(persona, segundo);
    }

    private static Pedido pedidoDe(Caso c, OffsetDateTime venceEn) {
        return new Pedido(c.persona(), c.segundoRol(), venceEn, "Cobertura de una ausencia", EVIDENCIA);
    }

    private static OffsetDateTime enHoras(int horas) {
        return OffsetDateTime.now().plusHours(horas);
    }

    @Test
    @DisplayName(
            "Dado un par que admite excepcion · Cuando la aprueba otra persona · Entonces el rol queda hasta que vence")
    void conSegundaPersona() {
        enTransaccionQueSeDeshace(() -> {
            Caso c = caso(true);
            UUID quienPide = operador();
            var conflicto = excepciones.conflictoDe(c.persona(), c.segundoRol(), como(quienPide));
            assertThat(conflicto.pares()).hasSize(1);
            assertThat(conflicto.admiteExcepcion()).isTrue();
            assertThat(excepciones.abiertas(como(quienPide)))
                    .noneMatch(e -> e.usuarioId().equals(c.persona()));
            rechaza("AP-CU08-03", () -> asignar(quienPide, c.persona(), c.segundoRol()));

            var pedida = excepciones.pedir(pedidoDe(c, enHoras(2)), como(quienPide));

            assertThat(pedida.estado()).isEqualTo("PENDIENTE");
            assertThat(asignaciones(c.persona())).isEqualTo(1);
            assertThat(excepciones.abiertas(como(quienPide))).anyMatch(e -> e.id().equals(pedida.id()));
            assertThat(excepciones
                            .pedir(pedidoDe(c, enHoras(3)), como(quienPide))
                            .id())
                    .isEqualTo(pedida.id());
            rechaza("AP-CU08-04", () -> excepciones.aprobar(pedida.id(), MOTIVO, EVIDENCIA, como(quienPide)));
            rechaza("AP-CU08-04", () -> excepciones.aprobar(pedida.id(), MOTIVO, EVIDENCIA, como(c.persona())));

            var aprobada = excepciones.aprobar(pedida.id(), MOTIVO, EVIDENCIA, como(operador()));

            assertThat(aprobada.estado()).isEqualTo("APROBADA");
            assertThat(columna(
                            """
                    SELECT a.vigente_hasta = e.vence_en FROM identidad.asignacion_rol a JOIN identidad.excepcion_segregacion e ON e.usuario_id = a.usuario_id AND e.rol_id = a.rol_id WHERE e.id = ?
                    """,
                            pedida.id()))
                    .isEqualTo(true);
            rechaza("AP-CU08-22", () -> excepciones.aprobar(pedida.id(), MOTIVO, EVIDENCIA, como(operador())));
        });
    }

    @Test
    @DisplayName(
            "Dado un par que no admite excepcion, o un plazo de mas de 24 horas · Cuando se pide · Entonces se rechaza")
    void loQueNoSePide() {
        enTransaccionQueSeDeshace(() -> {
            Caso nunca = caso(false);
            rechaza("AP-CU08-21", () -> excepciones.pedir(pedidoDe(nunca, enHoras(1)), como(operador())));
            Caso largo = caso(true);
            rechaza("AP-CU08-23", () -> excepciones.pedir(pedidoDe(largo, enHoras(25)), como(operador())));
            rechaza("AP-CU08-23", () -> excepciones.pedir(pedidoDe(largo, enHoras(-1)), como(operador())));
        });
    }

    @Test
    @DisplayName("Dado un pedido vencido o rechazado · Cuando se aprueba · Entonces se rechaza y no hay rol")
    void vencidaORechazada() {
        enTransaccionQueSeDeshace(() -> {
            Caso c = caso(true);
            UUID vieja = (UUID) columna(
                    """
                    INSERT INTO identidad.excepcion_segregacion (usuario_id, rol_id, motivo, estado, pedida_por, pedida_en, vence_en) VALUES (?, ?, 'vieja', 'PENDIENTE', ?, now() - interval '2 days', now() - interval '1 day') RETURNING id
                    """,
                    c.persona(),
                    c.segundoRol(),
                    operador());
            rechaza("AP-CU08-22", () -> excepciones.aprobar(vieja, MOTIVO, EVIDENCIA, como(operador())));

            var pedida = excepciones.pedir(pedidoDe(c, enHoras(1)), como(operador()));
            assertThat(excepciones
                            .rechazar(pedida.id(), MOTIVO, EVIDENCIA, como(operador()))
                            .estado())
                    .isEqualTo("RECHAZADA");
            rechaza("AP-CU08-22", () -> excepciones.aprobar(pedida.id(), MOTIVO, EVIDENCIA, como(operador())));
            assertThat(asignaciones(c.persona())).isEqualTo(1);
        });
    }

    @Test
    @DisplayName(
            "Dado un pedido sin aprobar · Cuando se escribe la asignacion directo en la base · Entonces la base la rechaza")
    void laBaseSinAprobacion() {
        enTransaccionQueSeDeshace(() -> {
            Caso c = caso(true);
            excepciones.pedir(pedidoDe(c, enHoras(1)), como(operador()));

            assertThatThrownBy(() -> escribirDirecto(c, enHoras(1))).hasMessageContaining("R-SEG-21: conflicto");
        });
    }

    @Test
    @DisplayName(
            "Dada una excepcion aprobada · Cuando se estira el rol mas alla de su plazo · Entonces la base lo rechaza")
    void laBaseNoDejaEstirarla() {
        enTransaccionQueSeDeshace(() -> {
            Caso c = caso(true);
            var pedida = excepciones.pedir(pedidoDe(c, enHoras(1)), como(operador()));
            excepciones.aprobar(pedida.id(), MOTIVO, EVIDENCIA, como(operador()));

            assertThatThrownBy(() -> semilla.execute(
                            """
                    UPDATE identidad.asignacion_rol SET vigente_hasta = now() + interval '30 days' WHERE usuario_id = ? AND rol_id = ?
                    """,
                            c.persona(),
                            c.segundoRol()))
                    .hasMessageContaining("R-SEG-21: conflicto");
        });
    }

    private static void escribirDirecto(Caso c, OffsetDateTime hasta) {
        semilla.execute(
                """
                    INSERT INTO identidad.asignacion_rol (usuario_id, rol_id, ambito, otorgada_por, otorgada_en, vigente_hasta) VALUES (?, ?, 'GLOBAL', ?, now(), ?::timestamptz)
                    """,
                c.persona(),
                c.segundoRol(),
                operador(),
                hasta);
    }
}
