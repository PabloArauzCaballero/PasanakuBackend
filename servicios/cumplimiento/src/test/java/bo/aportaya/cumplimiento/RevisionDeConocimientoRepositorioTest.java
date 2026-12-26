package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Tipo;
import bo.aportaya.cumplimiento.dominio.RevisionDeConocimiento.Resultado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-UIF-25 con el rol real del servicio (RLS forzada); los ataques directos a la base tambien van con ese rol. */
class RevisionDeConocimientoRepositorioTest extends EscenarioDeRevision {

    @Test
    @DisplayName("registrar no cambia el riesgo, no pide limitar la cuenta y no abre nada")
    void nadaMasCambia() {
        String antes = fotoDeLoDemas();
        registrar(analista, Resultado.OBSERVADA, QUE_SE_MIRO, HOY);
        assertThat(fotoDeLoDemas()).isEqualTo(antes);
    }

    @Test
    @DisplayName("reintento: el mismo pedido devuelve la que hay; otra persona u otro texto, no")
    void reintento() {
        var primera = registrar();
        var segunda = registrar();
        assertThat(segunda.esNueva()).isFalse();
        assertThat(segunda.revisionId()).isEqualTo(primera.revisionId());
        assertThat(segunda.proximaEl()).isEqualTo(primera.proximaEl());

        rechaza("AP-CU06-04", () -> registrar(operador(), Resultado.RATIFICADA, QUE_SE_MIRO, HOY));
        rechaza("AP-CU06-04", () -> registrar(analista, Resultado.OBSERVADA, QUE_SE_MIRO, HOY));
        assertThat(hechas()).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: ocho personas a la vez dejan una sola")
    void aLaVez() throws Exception {
        List<ContextoSesion> quienes = Stream.generate(this::operador).limit(8).toList();
        try (var hilos = Executors.newFixedThreadPool(8)) {
            var pedidos = quienes.stream()
                    .map(q -> (Callable<String>) () -> {
                        try {
                            registrar(q, Resultado.RATIFICADA, QUE_SE_MIRO, HOY);
                            return "ok";
                        } catch (ErrorDeNegocio e) {
                            return e.codigo().toString();
                        }
                    })
                    .toList();
            var salidas = new java.util.ArrayList<String>();
            for (var f : hilos.invokeAll(pedidos)) {
                salidas.add(f.get());
            }
            assertThat(salidas).containsOnlyOnce("ok").hasSize(8);
        }
        assertThat(hechas()).isEqualTo(1);
    }

    @Test
    @DisplayName("nadie revisa su propia cuenta, ni la ve")
    void laPropia() {
        ContextoSesion ella = como(persona);
        rechaza("AP-CU06-03", () -> registrar(ella, Resultado.RATIFICADA, QUE_SE_MIRO, HOY));
        rechaza("AP-CU06-03", () -> transaccion.execute(t -> a(HOY).consultar(calificacion, ella)));
        assertThat(hechas()).isZero();
    }

    @Test
    @DisplayName("si el riesgo cambio desde que se abrio, hay que volver a mirarlo")
    void elRiesgoCambio() {
        dslFixtura.execute(
                "UPDATE cumplimiento.calificacion_riesgo_cliente SET vigente_hasta = '2030-06-14' WHERE id = ?",
                calificacion);
        rechaza("AP-CU06-05", this::registrar);
    }

    @Test
    @DisplayName("limite: se registra desde que entra en el aviso, y el dia es el de Bolivia")
    void desdeElAviso() {
        // Vence el 10. Con cinco dias de aviso entra a la medianoche del 5 al 6.
        Instant antes = Instant.parse("2030-06-06T03:59:59Z");
        Instant justo = Instant.parse("2030-06-06T04:00:00Z");
        assertThat(de(Tipo.REVISION_CONOCIMIENTO, antes)).isEmpty();
        rechaza("AP-CU06-04", () -> registrar(analista, Resultado.RATIFICADA, QUE_SE_MIRO, antes));
        assertThat(de(Tipo.REVISION_CONOCIMIENTO, justo)).hasSize(1);
        assertThat(registrar(analista, Resultado.RATIFICADA, QUE_SE_MIRO, justo).registradaEl())
                .isEqualTo(LocalDate.of(2030, 6, 6));
    }

    @Test
    @DisplayName("completa la que ya estaba programada, en vez de sumar otra")
    void laProgramada() {
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.revision_periodica_kyc (usuario_id, fecha_programada, estado)
                VALUES (?, '2030-06-10', 'VENCIDA')
                """,
                persona);
        registrar();
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.revision_periodica_kyc WHERE usuario_id = ?", persona))
                .isEqualTo(1);
        assertThat(hechas()).isEqualTo(1);
    }

    @Test
    @DisplayName("quien mira el riesgo de una persona queda en la bitacora")
    void laLecturaDejaRastro() {
        var vista = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_cumplimiento");
            return a(HOY).consultar(calificacion, analista);
        });
        assertThat(vista.usuarioId()).isEqualTo(persona);
        assertThat(vista.venceEl()).isEqualTo(LocalDate.of(2030, 6, 10));
        assertThat(vista.anterior()).isEmpty();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM comun.bitacora_evento
                         WHERE entidad = 'calificacion_riesgo_cliente' AND entidad_id = ? AND accion = 'ACCESO_DATOS'
                           AND actor_usuario_id = ?
                        """,
                        calificacion,
                        analista.usuarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("lo registrado no se cambia ni se borra, y nadie firma por otra persona")
    void laBaseTambienLoImpide() {
        var hecha = registrar();
        for (String sql : List.of(
                "UPDATE cumplimiento.revision_periodica_kyc SET resultado = 'OBSERVADA' WHERE id = ?",
                "UPDATE cumplimiento.revision_periodica_kyc SET estado = 'VENCIDA' WHERE id = ?",
                "UPDATE cumplimiento.revision_periodica_kyc SET fecha_ejecutada = fecha_ejecutada + 30 WHERE id = ?")) {
            rechazaConElRol(sql, hecha.revisionId());
        }
        // Borrar: el servicio no tiene permiso, y a quien lo tiene lo frena la regla.
        assertThat(
                        contar(
                                "SELECT has_table_privilege('svc_cumplimiento', 'cumplimiento.revision_periodica_kyc', 'DELETE')::int"))
                .isZero();
        assertThat(rechazaLaBase("DELETE FROM cumplimiento.revision_periodica_kyc WHERE id = '%s'"
                        .formatted(hecha.revisionId())))
                .contains("R-UIF-25");
        rechazaConElRol(
                """
                INSERT INTO cumplimiento.revision_periodica_kyc
                    (usuario_id, ejecutada_por, fecha_programada, estado, resultado, fundamento, respaldo, fecha_ejecutada, registrada_en)
                VALUES (?, ?, '2031-01-01', 'EJECUTADA', 'RATIFICADA', 'Datos, ocupacion y movimientos sin cambios', 'EXP-2',
                        '2030-06-15', '2030-06-15T16:00:00Z')
                """,
                persona,
                fixtura.usuario());
    }

    private void rechazaConElRol(String sql, Object... valores) {
        assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_cumplimiento");
                    dsl.execute(
                            "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', 'BACKOFFICE', true)",
                            analista.usuarioId().toString());
                    return dsl.execute(sql, valores);
                }))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("R-UIF-25");
    }

    private static void rechaza(String codigo, org.assertj.core.api.ThrowableAssert.ThrowingCallable acto) {
        assertThatThrownBy(acto).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().toString())
                .isEqualTo(codigo));
    }

    private int hechas() {
        return contar(
                "SELECT count(*)::int FROM cumplimiento.revision_periodica_kyc WHERE usuario_id = ? AND estado = 'EJECUTADA'",
                persona);
    }

    /** Lo que una revision podria tentarse a cambiar: riesgo, diligencia, alertas, casos y avisos a otros servicios. */
    private static String fotoDeLoDemas() {
        var foto = new StringBuilder();
        for (String tabla : List.of(
                "calificacion_riesgo_cliente",
                "debida_diligencia",
                "alerta_monitoreo_lft",
                "caso_investigacion_lft",
                "evento_dominio")) {
            foto.append(dslFixtura
                    .fetchSingle(
                            "SELECT md5(coalesce(string_agg(t::text, '|' ORDER BY t.id), '')) FROM cumplimiento.%s t"
                                    .formatted(tabla))
                    .get(0, String.class));
        }
        return foto.toString();
    }
}
