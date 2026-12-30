package bo.aportaya.publicidad.enlaces;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.enlaces.dominio.Enlace;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-185 · lo que no se puede hacer: primero por el servicio, despues derecho contra la base con el rol real. */
class CU185RechazosTest extends BaseDeEnlaces {

    /** El mensaje con que la BASE rechaza la sentencia, o vacio si la acepto. */
    private static String laBase(String sql, Object... parametros) {
        try {
            dsl.transaction(c -> {
                c.dsl().execute(sql, parametros);
                throw new IllegalStateException("aceptada");
            });
            return "";
        } catch (DataAccessException e) {
            return String.valueOf(e.getMessage());
        } catch (IllegalStateException aceptada) {
            return "";
        }
    }

    @Test
    @DisplayName(
            "rechaza · servicio: destino, vencimiento, motivo, cursor e inexistentes salen con su codigo y sin efecto")
    void porElServicio() {
        Enlace enlace = crear(PERMITIDO);
        int v = enlace.version();

        rechaza("AP-CU185-01", () -> crear("http://aportaya.example"));
        rechaza("AP-CU185-01", () -> crear("https://ir.aportaya.example/e/" + enlace.codigo()));
        rechaza("AP-CU185-01", () -> cu185.proponerDestino(enlace.id(), "https://10.0.0.1", null, v, operador));
        rechaza(
                "AP-CU185-07",
                () -> cu185.crear("Vencido", PERMITIDO, AHORA.get().atOffset(ZoneOffset.UTC), null, operador));
        rechaza("AP-CU185-05", () -> cu185.cambiarEstado(enlace.id(), true, "  ", v, operador));
        rechaza("AP-CU185-08", () -> consultas.listar(null, false, 10, null, UUID.randomUUID(), operador));
        rechaza("AP-CU185-09", () -> consultas.uno(UUID.randomUUID(), operador));
        rechaza("AP-CU185-09", () -> consultas.historial(UUID.randomUUID(), null, null, null, operador));
        rechaza("AP-CU185-09", () -> cu185.decidir(enlace.id(), UUID.randomUUID(), true, null, aprobador));

        assertThat(consultas.uno(enlace.id(), operador).version()).isEqualTo(v);
    }

    @Test
    @DisplayName("rechaza · servicio: sin destino no se pausa; un rechazo pide motivo; lo reemplazado ya no se decide")
    void propuestas() {
        Enlace enlace = crear(AJENO);
        UUID primera = enlace.pendiente().orElseThrow().id();
        rechaza("AP-CU185-06", () -> cu185.cambiarEstado(enlace.id(), true, "x", enlace.version(), operador));
        rechaza("AP-CU185-05", () -> cu185.decidir(enlace.id(), primera, false, null, aprobador));

        Enlace otra = cu185.proponerDestino(enlace.id(), AJENO + "/2", null, enlace.version(), operador);
        rechaza("AP-CU185-04", () -> cu185.decidir(enlace.id(), primera, true, null, aprobador));

        // La propuesta de un enlace no se decide desde otro.
        UUID segunda = otra.pendiente().orElseThrow().id();
        rechaza("AP-CU185-09", () -> cu185.decidir(crear(PERMITIDO).id(), segunda, true, null, aprobador));

        Enlace rechazado = cu185.decidir(enlace.id(), segunda, false, "no es nuestro", aprobador);
        assertThat(rechazado.situacion(consultas.ahora())).isEqualTo("SIN_DESTINO");
        assertThat(rechazado.pendiente()).isEmpty();
        assertThat(abrir(enlace)).isEmpty();
    }

    @Test
    @DisplayName("rechaza una fecha nueva en el pasado, pero deja renombrar un enlace ya vencido")
    void renombrarVencido() {
        var vence = AHORA.get()
                .plusSeconds(5)
                .truncatedTo(java.time.temporal.ChronoUnit.MICROS)
                .atOffset(ZoneOffset.UTC);
        Enlace enlace = cu185.crear("Con fecha", PERMITIDO, vence, null, operador);
        pasan(10);
        Enlace editado = cu185.editar(enlace.id(), "Otro nombre", vence, enlace.version(), operador);
        assertThat(editado.nombre()).isEqualTo("Otro nombre");
        rechaza(
                "AP-CU185-07",
                () -> cu185.editar(enlace.id(), "Otro nombre", vence.plusSeconds(1), editado.version(), operador));
    }

    @Test
    @DisplayName("rechaza · R-ENL-01: la base no deja cambiar el codigo ni guardar uno sin forma")
    void codigoFijo() {
        Enlace enlace = crear(PERMITIDO);
        assertThat(laBase("UPDATE publicidad.enlace_corto SET codigo = 'AAAAAAAAAA' WHERE id = ?", enlace.id()))
                .contains("R-ENL-01");
        assertThat(
                        laBase(
                                """
                        INSERT INTO publicidad.enlace_corto (codigo, nombre, estado, version, creado_por, actualizado_en)
                        VALUES ('1', 'x', 'SIN_DESTINO', 1, gen_random_uuid(), now())
                        """))
                .contains("ck_enlace_corto_codigo");
    }

    @Test
    @DisplayName(
            "rechaza · R-ENL-02: la base no publica un destino sin propuesta aprobada de ese enlace, ni uno que no sea https")
    void destinoSinAprobar() {
        Enlace enlace = crear(PERMITIDO);
        assertThat(laBase("UPDATE publicidad.enlace_corto SET destino_vigente = ? WHERE id = ?", AJENO, enlace.id()))
                .contains("R-ENL-02");
        assertThat(laBase("UPDATE publicidad.enlace_corto SET destino_vigente = NULL WHERE id = ?", enlace.id()))
                .contains("ck_enlace_corto_destino");
        assertThat(laBase(
                        """
                        INSERT INTO publicidad.propuesta_destino_enlace
                            (enlace_corto_id, destino, anfitrion, via, estado, propuesta_por, propuesta_en)
                        VALUES (?, 'http://x.example', 'x.example', 'LISTA_PERMITIDA', 'APROBADA', gen_random_uuid(), now())
                        """,
                        enlace.id()))
                .contains("ck_propuesta_destino_enlace_https");
    }

    @Test
    @DisplayName(
            "rechaza · R-ENL-03: la base no deja aprobarse a si mismo, ni cambiar lo decidido, ni editar lo propuesto")
    void cuatroOjosEnLaBase() {
        Enlace enlace = crear(AJENO);
        UUID propuesta = enlace.pendiente().orElseThrow().id();
        assertThat(laBase(
                        """
                        UPDATE publicidad.propuesta_destino_enlace
                           SET estado = 'APROBADA', resuelta_por = propuesta_por, resuelta_en = now() WHERE id = ?
                        """,
                        propuesta))
                .contains("ck_propuesta_destino_enlace_cuatro_ojos");
        assertThat(laBase(
                        "UPDATE publicidad.propuesta_destino_enlace SET destino = 'https://z.example' WHERE id = ?",
                        propuesta))
                .contains("R-ENL-03");
        cu185.decidir(enlace.id(), propuesta, false, "no", aprobador);
        assertThat(laBase(
                        "UPDATE publicidad.propuesta_destino_enlace SET estado = 'PENDIENTE' WHERE id = ?", propuesta))
                .contains("R-ENL-03");
    }

    @Test
    @DisplayName("rechaza · R-ENL-04: la base no admite dos propuestas pendientes del mismo enlace")
    void unaPendiente() {
        Enlace enlace = crear(AJENO);
        assertThat(laBase(
                        """
                        INSERT INTO publicidad.propuesta_destino_enlace
                            (enlace_corto_id, destino, anfitrion, via, estado, propuesta_por, propuesta_en)
                        VALUES (?, 'https://x.example', 'x.example', 'OTRA_PERSONA', 'PENDIENTE', gen_random_uuid(), now())
                        """,
                        enlace.id()))
                .contains("uq_propuesta_destino_enlace_pendiente");
    }

    @Test
    @DisplayName("rechaza · rol real: el servicio no puede editar ni borrar el historial, ni borrar un enlace")
    void historialSellado() {
        Enlace enlace = crear(PERMITIDO);
        assertThat(laBase("UPDATE publicidad.historial_enlace SET motivo = 'x' WHERE enlace_corto_id = ?", enlace.id()))
                .contains("permission denied");
        assertThat(laBase("DELETE FROM publicidad.historial_enlace WHERE enlace_corto_id = ?", enlace.id()))
                .contains("permission denied");
        assertThat(laBase("DELETE FROM publicidad.enlace_corto WHERE id = ?", enlace.id()))
                .contains("permission denied");
    }
}
