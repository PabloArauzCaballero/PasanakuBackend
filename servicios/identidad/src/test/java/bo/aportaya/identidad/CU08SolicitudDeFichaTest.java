package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.ReglasDeGobierno;
import bo.aportaya.identidad.aplicacion.SolicitudesDeFicha;
import bo.aportaya.identidad.aplicacion.SolicitudesDeFicha.Pedido;
import bo.aportaya.identidad.dominio.SolicitudDeFicha;
import bo.aportaya.identidad.infraestructura.SolicitudesDeFichaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.UUID;
import java.util.function.Supplier;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-08 · la ficha de una cuenta interna entre dos personas, contra PostgreSQL real con {@code svc_identidad}. */
class CU08SolicitudDeFichaTest extends BaseDeGobiernoCU08 {

    private static final String MOTIVO = "Cuenta sembrada sin ficha";

    private static SolicitudesDeFicha fichas() {
        Datos datos = new Datos(dsl);
        return new SolicitudesDeFicha(
                datos,
                new SolicitudesDeFichaRepositorio(),
                new ReglasDeGobierno(DOBLE_DE_STEP_UP, datos),
                new bo.aportaya.plataforma.mensajeria.Outbox("identidad"),
                Reloj.delSistema());
    }

    /** Una cuenta con un cargo del personal y sin fila en usuario_interno. */
    private static UUID sinFicha() {
        UUID persona = fixtura.usuario(TelefonosDePrueba.unico());
        UUID rol = rol("GU_B_LEER_A");
        semilla.execute("UPDATE identidad.rol SET departamento = 'SISTEMAS' WHERE id = ?", rol);
        fixtura.asignarRol(persona, rol, operador());
        return persona;
    }

    private static int fichasDe(UUID persona) {
        return (Integer) columna("SELECT count(*)::int FROM identidad.usuario_interno WHERE usuario_id = ?", persona);
    }

    private static Pedido pedido(UUID persona) {
        return new Pedido(persona, " Operaciones ", "Analista", MOTIVO, EVIDENCIA);
    }

    private static <T> void rechaza(String codigo, Supplier<T> acto) {
        org.assertj.core.api.Assertions.assertThatThrownBy(acto::get)
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo(codigo));
    }

    @Test
    @DisplayName(
            "Dada una cuenta con cargo interno y sin ficha · Cuando una persona la pide y otra la aprueba · Entonces queda la ficha, quien pidio y quien aprobo, y el hecho para la bitacora")
    void entreDosPersonas() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = sinFicha();
            ContextoSesion pide = como(operador());
            ContextoSesion aprueba = como(operador());
            assertThat(fichas().tablero(pide).sinFicha())
                    .extracting(c -> c.usuarioId())
                    .contains(persona);

            SolicitudDeFicha pedida = fichas().pedir(pedido(persona), pide);
            SolicitudDeFicha repetida = fichas().pedir(pedido(persona), pide);

            assertThat(repetida.id()).isEqualTo(pedida.id());
            assertThat(pedida.departamento()).isEqualTo("Operaciones");
            assertThat(fichasDe(persona)).as("pedir no crea nada").isZero();

            SolicitudDeFicha aprobada = fichas().aprobar(pedida.id(), MOTIVO, EVIDENCIA, aprueba);

            assertThat(aprobada.estado()).isEqualTo("APROBADA");
            assertThat(fichasDe(persona)).isEqualTo(1);
            assertThat((Integer) columna(
                            "SELECT count(*)::int FROM identidad.solicitud_de_ficha WHERE id = ? AND pedida_por = ? AND resuelta_por = ?",
                            pedida.id(),
                            pide.usuarioId(),
                            aprueba.usuarioId()))
                    .isEqualTo(1);
            assertThat(eventos("identidad.usuario_interno_actualizado", persona))
                    .isEqualTo(1);
            assertThat(fichas().tablero(pide).sinFicha())
                    .extracting(c -> c.usuarioId())
                    .doesNotContain(persona);
            rechaza("AP-CU08-27", () -> fichas().aprobar(pedida.id(), MOTIVO, EVIDENCIA, aprueba));
            rechaza("AP-CU08-26", () -> fichas().pedir(pedido(persona), pide));
        });
    }

    @Test
    @DisplayName(
            "Dado un pedido de ficha · Cuando lo resuelve quien lo pidio, la persona de la cuenta o alguien sin segundo factor · Entonces no queda ficha")
    void nadieSolo() {
        enTransaccionQueSeDeshace(() -> {
            UUID persona = sinFicha();
            ContextoSesion pide = como(operador());

            rechaza("AP-CU08-04", () -> fichas().pedir(pedido(persona), como(persona)));
            UUID solicitud = fichas().pedir(pedido(persona), pide).id();
            rechaza("AP-CU08-04", () -> fichas().aprobar(solicitud, MOTIVO, EVIDENCIA, pide));
            rechaza("AP-CU08-04", () -> fichas().aprobar(solicitud, MOTIVO, EVIDENCIA, como(persona)));
            rechaza("AP-CU08-09", () -> fichas().aprobar(solicitud, MOTIVO, "otra", como(operador())));
            assertThat(fichasDe(persona)).isZero();

            fichas().rechazar(solicitud, MOTIVO, EVIDENCIA, como(operador()));
            assertThat(fichasDe(persona)).isZero();
        });
    }

    @Test
    @DisplayName(
            "Dado el rol del servicio · Cuando escribe la solicitud a nombre de otro o cambia lo resuelto · Entonces la base lo rechaza con R-SEG-38")
    void laBaseTambienLoImpide() {
        baseRechaza((actor, otra) -> dsl.execute(ALTA, fixtura.usuario(TelefonosDePrueba.unico()), otra));
        baseRechaza((actor, otra) -> dsl.execute(ALTA, actor, actor));
        baseRechaza((actor, otra) -> {
            dsl.execute(ALTA, otra, actor);
            dsl.execute(APRUEBA_SOLO, actor, otra);
        });
        baseRechaza((actor, otra) -> {
            dsl.execute(ALTA, otra, actor);
            dsl.execute("UPDATE identidad.solicitud_de_ficha SET cargo = 'otro' WHERE usuario_id = ?", otra);
        });
    }

    private static final String ALTA =
            """
            INSERT INTO identidad.solicitud_de_ficha (usuario_id, departamento, cargo, motivo, estado, pedida_por, pedida_en)
            VALUES (?, 'x', 'y', 'motivo de prueba', 'PENDIENTE', ?, now())
            """;

    private static final String APRUEBA_SOLO =
            """
            UPDATE identidad.solicitud_de_ficha
               SET estado = 'APROBADA', resuelta_por = ?, resuelta_en = now(), motivo_resolucion = 'solo'
             WHERE usuario_id = ?
            """;

    private static void baseRechaza(java.util.function.BiConsumer<UUID, UUID> intento) {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> transaccion.execute(estado -> {
                    estado.setRollbackOnly();
                    UUID actor = fixtura.usuario(TelefonosDePrueba.unico());
                    UUID otra = fixtura.usuario(TelefonosDePrueba.unico());
                    dsl.execute(
                            "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', 'BACKOFFICE', true)",
                            actor.toString());
                    intento.accept(actor, otra);
                    return null;
                }))
                .isInstanceOf(DataAccessException.class);
    }
}
