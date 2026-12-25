package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-06 · R-UIF-22 en la base: quien puede levantar un freno de salidas, aunque el codigo no lo comprobara. */
class CU06FrenoRechazosTest extends BaseDeCribados {

    private static final String LIBERAR =
            "UPDATE cumplimiento.freno_de_salidas SET liberado_en = now(), liberado_por = ? WHERE origen_id = ?";

    private UUID cribado;
    private UUID primera;
    private UUID persona;

    @BeforeEach
    void coincidenciaConFreno() {
        cribado = UUID.randomUUID();
        primera = usuario();
        persona = usuario();
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.cribado_contraparte
                    (id, tipo_contraparte, referencia_id, usuario_id, resultado, coincidencias, fuerza,
                     documento_comparado, versiones_listas, solicitado_por, clave_idempotencia)
                VALUES (?, 'PERSONA_NATURAL', ?, ?, 'COINCIDENCIA_POTENCIAL', 1, 'FUERTE', true, 'V', 'PRUEBA', ?)
                """,
                cribado,
                persona,
                persona,
                cribado.toString());
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.freno_de_salidas (usuario_id, causa, origen_id, puesto_en)
                VALUES (?, 'COINCIDENCIA', ?, now())
                """,
                persona,
                cribado);
    }

    /** Con {@code quien} en sesion, como lo deja {@code Datos.conContexto}. */
    private static int enSesion(UUID quien, String sentencia, Object... parametros) {
        return dslFixtura.transactionResult(t -> {
            t.dsl().execute("SELECT set_config('app.usuario_id', ?, true)", String.valueOf(quien));
            return t.dsl().execute(sentencia, parametros);
        });
    }

    private void rechaza(UUID quien) {
        assertThatThrownBy(() -> enSesion(quien, LIBERAR, quien, cribado)).hasMessageContaining("otra persona");
    }

    @Test
    @DisplayName("rechaza levantar el freno con la coincidencia sin resolver o confirmada (R-UIF-22)")
    void sinDescartar() {
        rechaza(usuario());
        resolverCon(cribado, "CONFIRMADA", primera);
        rechaza(usuario());
    }

    @Test
    @DisplayName("rechaza que lo levante quien la descarto, o nadie, y que cambie despues de levantado (R-UIF-22)")
    void mismaPersona() {
        resolverCon(cribado, "DESCARTADA", primera);
        rechaza(primera);
        rechaza(persona);
        assertThatThrownBy(() -> dslFixtura.execute(LIBERAR, null, cribado)).hasMessageContaining("R-UIF-22");
        UUID otra = usuario();
        assertThat(enSesion(otra, LIBERAR, otra, cribado)).isEqualTo(1);
        assertThatThrownBy(() -> enSesion(otra, LIBERAR, otra, cribado)).hasMessageContaining("no cambia mas");
    }

    @Test
    @DisplayName("rechaza que alguien firme por otra persona al resolver, liberar o decidir (R-UIF-22)")
    void firmarPorOtro() {
        UUID otra = usuario();
        String resolver =
                "UPDATE cumplimiento.cribado_contraparte SET resultado = 'DESCARTADA', resuelto_por = ?, resuelto_en = now() WHERE id = ?";
        assertThatThrownBy(() -> enSesion(primera, resolver, otra, cribado))
                .hasMessageContaining("nadie firma por otro");
        resolverCon(cribado, "DESCARTADA", primera);
        assertThatThrownBy(() -> enSesion(primera, LIBERAR, otra, cribado))
                .hasMessageContaining("nadie firma por otro");
        controlEncendido(false);
        String proponer = "UPDATE cumplimiento.control_de_personas SET propuesto_por = ?, propuesto_en = now()";
        assertThatThrownBy(() -> enSesion(primera, proponer, otra)).hasMessageContaining("nadie firma por otro");
        controlEncendido(true);
    }

    @Test
    @DisplayName("rechaza que alguien resuelva su propia coincidencia (R-UIF-26)")
    void resolverLoPropio() {
        assertThatThrownBy(() -> enSesion(
                        persona,
                        "UPDATE cumplimiento.cribado_contraparte SET resultado = 'DESCARTADA', resuelto_por = ?, resuelto_en = now() WHERE id = ?",
                        persona,
                        cribado))
                .hasMessageContaining("R-UIF-26");
    }

    @Test
    @DisplayName("rechaza terminar el control de alta sin haber cribado a la persona (R-UIF-22)")
    void altaSinCribar() {
        UUID espera = dslFixtura
                .fetchOne(
                        "INSERT INTO cumplimiento.persona_por_cribar (usuario_id, verificacion_id, pedido_en) VALUES (?, gen_random_uuid(), now()) RETURNING id",
                        persona)
                .get(0, UUID.class);
        dslFixtura.execute(
                "INSERT INTO cumplimiento.freno_de_salidas (usuario_id, causa, origen_id, puesto_en) VALUES (?, 'CONTROL_DE_ALTA', ?, now())",
                persona,
                espera);
        assertThatThrownBy(() -> dslFixtura.execute(LIBERAR, null, espera)).hasMessageContaining("R-UIF-22");
        dslFixtura.execute("UPDATE cumplimiento.persona_por_cribar SET cribada_en = now() WHERE id = ?", espera);
        assertThat(dslFixtura.execute(LIBERAR, null, espera)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza que el control se aplique con una sola persona (R-UIF-25)")
    void aplicarSola() {
        controlEncendido(false);
        UUID sola = usuario();
        assertThatThrownBy(() -> enSesion(
                        sola,
                        """
                        UPDATE cumplimiento.control_de_personas SET modo = 'APLICA', propuesto_por = ?, propuesto_en = now(),
                               aprobado_por = ?, aprobado_en = now()
                        """,
                        sola,
                        sola))
                .hasMessageContaining("ck_control_de_personas_dos");
        controlEncendido(true);
    }

    @Test
    @DisplayName("rechaza que alguien apague el control o deje de exigirlo, y que nazca ya aplicado (R-UIF-25)")
    void apagarloAMano() {
        controlEncendido(true);
        for (String cambio : java.util.List.of(
                "UPDATE cumplimiento.control_de_personas SET encendido = false",
                "UPDATE cumplimiento.control_de_personas SET exigido = NOT exigido",
                "UPDATE cumplimiento.control_de_personas SET encendido_desde = now()")) {
            assertThatThrownBy(() -> enSesion(primera, cambio))
                    .as(cambio)
                    .hasMessageContaining("solo lo enciende o lo apaga el arranque");
        }
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO cumplimiento.control_de_personas
                            (encendido, exigido, modo, propuesto_por, propuesto_en, aprobado_por, aprobado_en, actualizado_en)
                        VALUES (true, true, 'APLICA', ?, now(), ?, now(), now())
                        """,
                        usuario(),
                        usuario()))
                .hasMessageContaining("nace solo contando");
    }

    private void descarteDe(String huella, String previa, String resultado, String despues) {
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO cumplimiento.cribado_contraparte
                            (tipo_contraparte, referencia_id, usuario_id, resultado, coincidencias, documento_comparado,
                             versiones_listas, solicitado_por, clave_idempotencia, creado_en, huella_coincidencias,
                             decision_previa_id)
                        SELECT tipo_contraparte, referencia_id, usuario_id, ?, 1, true, 'V2', 'PRUEBA', gen_random_uuid()::text,
                               resuelto_en + ?::interval, ?, CASE WHEN ? THEN id END
                          FROM cumplimiento.cribado_contraparte WHERE id = ?
                        """,
                        resultado,
                        despues,
                        huella,
                        previa != null,
                        cribado))
                .hasMessageContaining("R-UIF-23");
    }

    @Test
    @DisplayName(
            "rechaza dar por resuelta una coincidencia distinta, vencida, sin decision anterior o con otro resultado (R-UIF-23)")
    void descarteQueNoRige() {
        dslFixtura.execute("DELETE FROM cumplimiento.freno_de_salidas WHERE origen_id = ?", cribado);
        dslFixtura.execute(
                "ALTER TABLE cumplimiento.cribado_contraparte DISABLE TRIGGER tg_cribado_contraparte_transicion");
        dslFixtura.execute(
                "UPDATE cumplimiento.cribado_contraparte SET huella_coincidencias = 'h1' WHERE id = ?", cribado);
        dslFixtura.execute(
                "ALTER TABLE cumplimiento.cribado_contraparte ENABLE TRIGGER tg_cribado_contraparte_transicion");
        resolverCon(cribado, "DESCARTADA", primera);
        descarteDe("h2", "si", "DESCARTE_VIGENTE", "1 day");
        descarteDe("h1", "si", "DESCARTE_VIGENTE", "12 months");
        descarteDe("h1", null, "DESCARTE_VIGENTE", "1 day");
        descarteDe("h1", "si", "COINCIDENCIA_POTENCIAL", "1 day");
    }
}
