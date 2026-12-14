package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU136GobernarCuentasDeServicio;
import bo.aportaya.identidad.aplicacion.CU136GobernarCuentasDeServicio.Candidata;
import bo.aportaya.identidad.aplicacion.CU136GobernarCuentasDeServicio.PedidoDeAlta;
import bo.aportaya.identidad.infraestructura.Argon2Hasheador;
import bo.aportaya.identidad.infraestructura.CredencialRepositorio;
import bo.aportaya.identidad.infraestructura.CuentasDeServicioRepositorio;
import bo.aportaya.identidad.infraestructura.GobiernoDeAccesosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-136 · candidatas a cuenta de servicio (L3, 2026-12-12) contra PostgreSQL real: lo que alimenta el selector del
 * registro. Correcto (aparece), limite (dos roles SERVICIO_*: toma el primero, como el registro) e invalido (no aparecen
 * los ya registrados, los sin rol de servicio, los suspendidos, los de asignacion revocada o vencida, ni quien consulta).
 *
 * <p>Doble declarado (regla 65): la evidencia step-up es la de {@link BaseDeGobiernoCU08}.
 */
class CU136CandidatasTest extends BaseDeGobiernoCU08 {

    private static CU136GobernarCuentasDeServicio casoDeUso;

    @BeforeAll
    static void armarCU136() {
        casoDeUso = new CU136GobernarCuentasDeServicio(
                new Datos(dsl),
                new CuentasDeServicioRepositorio(),
                accesos,
                new GobiernoDeAccesosRepositorio(),
                new CredencialRepositorio(),
                new Argon2Hasheador("pimienta-de-prueba"),
                DOBLE_DE_STEP_UP,
                new Outbox("identidad"),
                Reloj.delSistema(),
                Duration.ofDays(90));
    }

    private static String sufijo() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    /** A user carrying a freshly created SERVICIO_* role (unique code), with nothing registered yet. */
    private static UUID conRolDeServicio(String codigo) {
        UUID usuario = operador();
        fixtura.asignarRol(usuario, rolLlamado(codigo), operador());
        return usuario;
    }

    private static List<UUID> idsDe(List<Candidata> candidatas) {
        return candidatas.stream().map(Candidata::usuarioId).toList();
    }

    @Test
    @DisplayName("Dado un usuario ACTIVO con un rol SERVICIO_* vigente y sin cuenta · Cuando se piden las candidatas ·"
            + " Entonces aparece con su codigo publico y ese rol")
    void apareceLaCuentaAprovisionada() {
        enTransaccionQueSeDeshace(() -> {
            String codigo = "SERVICIO_L3_" + sufijo();
            UUID usuario = conRolDeServicio(codigo);

            List<Candidata> candidatas = casoDeUso.listarCandidatas(como(operador()));

            assertThat(candidatas).singleElement().satisfies(c -> {
                assertThat(c.usuarioId()).isEqualTo(usuario);
                assertThat(c.rolCodigo()).isEqualTo(codigo);
                assertThat(c.codigoPublico())
                        .isEqualTo(columna("SELECT codigo_publico FROM identidad.usuario WHERE id = ?", usuario));
            });
        });
    }

    @Test
    @DisplayName(
            "Dado un usuario con dos roles SERVICIO_* · Cuando se piden las candidatas · Entonces aparece una sola vez,"
                    + " con el primero en orden alfabetico (el que tomaria el registro)")
    void dosRolesUnaSolaFila() {
        enTransaccionQueSeDeshace(() -> {
            String s = sufijo();
            UUID usuario = conRolDeServicio("SERVICIO_L3_B" + s);
            fixtura.asignarRol(usuario, rolLlamado("SERVICIO_L3_A" + s), operador());

            assertThat(casoDeUso.listarCandidatas(como(operador())))
                    .singleElement()
                    .satisfies(c -> assertThat(c.rolCodigo()).isEqualTo("SERVICIO_L3_A" + s));
        });
    }

    @Test
    @DisplayName("Dada una cuenta ya registrada por CU-136 · Cuando se piden las candidatas · Entonces ya no aparece")
    void laRegistradaSaleDeLaLista() {
        enTransaccionQueSeDeshace(() -> {
            UUID actor = operador();
            UUID usuario = conRolDeServicio("SERVICIO_L3_" + sufijo());
            assertThat(idsDe(casoDeUso.listarCandidatas(como(actor)))).contains(usuario);

            casoDeUso.registrar(
                    new PedidoDeAlta(
                            usuario, "Servicio de prueba", OffsetDateTime.now().plusDays(30), "Alta", EVIDENCIA),
                    como(actor));

            assertThat(idsDe(casoDeUso.listarCandidatas(como(actor)))).doesNotContain(usuario);
        });
    }

    @Test
    @DisplayName(
            "Dados usuarios sin rol de servicio, suspendidos, con la asignacion revocada o vencida, y quien consulta"
                    + " · Cuando se piden las candidatas · Entonces ninguno aparece")
    void losQueNoSonCandidatos() {
        enTransaccionQueSeDeshace(() -> {
            UUID sinServicio = operador();
            fixtura.asignarRol(sinServicio, rolLlamado("GU_L3_" + sufijo()), operador());
            UUID suspendido = conRolDeServicio("SERVICIO_L3_" + sufijo());
            semilla.execute("UPDATE identidad.usuario SET estado = 'SUSPENDIDO' WHERE id = ?", suspendido);
            UUID revocado = conRolDeServicio("SERVICIO_L3_" + sufijo());
            semilla.execute(
                    """
                    UPDATE identidad.asignacion_rol SET revocada_en = now(), motivo_revocacion = 'prueba'
                    WHERE usuario_id = ?
                    """,
                    revocado);
            UUID vencido = conRolDeServicio("SERVICIO_L3_" + sufijo());
            semilla.execute(
                    """
                    UPDATE identidad.asignacion_rol SET otorgada_en = now() - interval '2 days',
                    vigente_hasta = now() - interval '1 day' WHERE usuario_id = ?
                    """,
                    vencido);
            UUID yoMismo = conRolDeServicio("SERVICIO_L3_" + sufijo());

            assertThat(casoDeUso.listarCandidatas(como(yoMismo))).isEmpty();
        });
    }
}
