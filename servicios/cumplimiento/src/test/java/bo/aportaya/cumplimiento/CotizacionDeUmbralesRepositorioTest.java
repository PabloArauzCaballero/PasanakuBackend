package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.ConsultarFormulariosDeOperaciones;
import bo.aportaya.cumplimiento.aplicacion.RecibirOperacionUif.Resultado;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.DiaSinCotizacion;
import bo.aportaya.cumplimiento.infraestructura.FormulariosDeOperacionesRepositorio;
import bo.aportaya.cumplimiento.infraestructura.MedicionCorregidaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 102 · con que cotizacion se mide una operacion en bolivianos. El dia 0 es el 2026-11-10. Valores sinteticos. */
class CotizacionDeUmbralesRepositorioTest extends EscenarioDeUmbrales {

    private String conQue(UUID id) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT concat_ws(' ', monto_equivalente_usd, tipo_cambio_aplicado, cotizacion_fecha, cotizacion_fuente)
                          FROM cumplimiento.operacion_evaluada_uif WHERE transaccion_id = ?
                        """,
                        id)
                .get(0, String.class);
    }

    @Test
    @DisplayName("correcto: divide por la vigente y guarda cual fue; el acumulado usa lo ya medido, no lo recalcula")
    void vigente() {
        cotizacion("2026-11-10", "10.00", "BCB");
        cotizacion("2026-11-11", "5.00", "BCB");
        UUID antes = confirmar("RECARGA", "9999.00", "BOB", mediodia(0));
        avisar(antes);
        assertThat(conQue(antes)).isEqualTo("999.90 10.000000 2026-11-10 BCB");
        assertThat(registradas("PCC-01")).isEmpty();
        UUID despues = confirmar("RECARGA", "100.00", "BOB", mediodia(1));
        avisar(despues);
        assertThat(conQue(despues)).isEqualTo("20.00 5.000000 2026-11-11 BCB");
        assertThat(registradas("PCC-01")).containsExactly(despues);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.registro_operacion_relevante
                         WHERE transaccion_id = ? AND tipo_cambio_aplicado = 5 AND monto_equivalente_usd = 20
                           AND monto_acumulado_ventana = 1019.90
                        """,
                        despues))
                .isEqualTo(1);
    }

    // Calendario de las cuatro pruebas: el dia 0 es el martes 2026-11-10; -11 es el viernes 30 de octubre, -10 y -9 el
    // fin de
    // semana y -8 el lunes 2 de noviembre, feriado (Todos Santos).

    @Test
    @DisplayName(
            "correcto: un dia habil se mide solo con la de ese dia; con la de ayer queda pendiente hasta que llega")
    void diaHabil() {
        cotizacion("2026-11-09", "6.96", "BCB");
        UUID carga = confirmar("RECARGA", "9000.00", "BOB", mediodia(0));
        assertThat(avisar(carga)).isEqualTo(Resultado.PENDIENTE);
        assertThat(conQue(carga)).isEmpty();
        cotizacion("2026-11-10", "7.00", "BCB");
        puestaAlDia().ejecutar();
        assertThat(conQue(carga)).isEqualTo("1285.71 7.000000 2026-11-10 BCB");
    }

    @Test
    @DisplayName("limite: en fin de semana se mide con la del viernes, y queda guardado que es de un dia anterior")
    void finDeSemana() {
        cotizacion("2026-10-30", "6.96", "BCB");
        UUID sabado = confirmar("RECARGA", "696.00", "BOB", mediodia(-10));
        UUID domingo = confirmar("RECARGA", "696.00", "BOB", mediodia(-9));
        assertThat(avisar(sabado)).isEqualTo(Resultado.EVALUADA);
        assertThat(avisar(domingo)).isEqualTo(Resultado.EVALUADA);
        assertThat(conQue(domingo)).isEqualTo("100.00 6.960000 2026-10-30 BCB");
    }

    @Test
    @DisplayName("limite: en un feriado largo sigue la del viernes; el primer dia habil ya pide la suya")
    void feriadoLargo() {
        dslFixtura.execute(
                """
                INSERT INTO catalogo.dia_no_habil (fecha, descripcion, alcance)
                VALUES ('2026-11-02', 'Todos Santos', 'NACIONAL') ON CONFLICT DO NOTHING
                """);
        cotizacion("2026-10-30", "6.96", "BCB");
        UUID lunesFeriado = confirmar("RECARGA", "696.00", "BOB", mediodia(-8));
        UUID martes = confirmar("RECARGA", "696.00", "BOB", mediodia(-7));
        assertThat(avisar(lunesFeriado)).isEqualTo(Resultado.EVALUADA);
        assertThat(conQue(lunesFeriado)).isEqualTo("100.00 6.960000 2026-10-30 BCB");
        assertThat(avisar(martes)).isEqualTo(Resultado.PENDIENTE);
    }

    @Test
    @DisplayName("limite: con un feriado largo, la del ultimo dia habil vale a los cinco dias y a los seis ya no")
    void topeDeAntiguedad() {
        dslFixtura.execute(
                """
                INSERT INTO catalogo.dia_no_habil (fecha, descripcion, alcance)
                SELECT d, 'sintetico-tope', 'NACIONAL'
                  FROM unnest(ARRAY['2026-11-02', '2026-11-03', '2026-11-04', '2026-11-05']::date[]) d
                ON CONFLICT DO NOTHING
                """);
        try {
            cotizacion("2026-10-30", "6.96", "BCB");
            UUID quinto = confirmar("RECARGA", "696.00", "BOB", mediodia(-6));
            UUID sexto = confirmar("RECARGA", "9000.00", "BOB", mediodia(-5));
            assertThat(avisar(quinto)).isEqualTo(Resultado.EVALUADA);
            assertThat(conQue(quinto)).isEqualTo("100.00 6.960000 2026-10-30 BCB");
            assertThat(avisar(sexto)).isEqualTo(Resultado.PENDIENTE);
            assertThat(conQue(sexto)).isEmpty();
        } finally {
            dslFixtura.execute("DELETE FROM catalogo.dia_no_habil WHERE descripcion = 'sintetico-tope'");
        }
    }

    @Test
    @DisplayName(
            "invalido: sin la del ultimo dia habil no se toma una mas vieja ni una posterior: no se inventa un valor")
    void sinCotizacionPublicada() {
        cotizacion("2026-10-29", "6.96", "BCB");
        cotizacion("2026-11-03", "7.00", "BCB");
        UUID sabado = confirmar("RECARGA", "9000.00", "BOB", mediodia(-10));
        assertThat(avisar(sabado)).isEqualTo(Resultado.PENDIENTE);
        assertThat(estado(sabado)).isEqualTo("PENDIENTE_TIPO_CAMBIO");
        assertThat(conQue(sabado)).isEmpty();
    }

    @Test
    @DisplayName("invalido: ni la inversa, ni otra fuente, ni otra moneda sirven: queda pendiente")
    void noSirven() {
        dslFixtura.execute(
                """
                INSERT INTO catalogo.tipo_cambio (moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, cargado_en)
                VALUES ('BOB', 'USD', '2026-11-10', 0.143678, 'MANUAL', now()), ('USD', 'BOB', '2026-11-10', 6.96, 'PROVEEDOR', now())
                """);
        UUID carga = confirmar("RECARGA", "9000.00", "BOB", mediodia(0));
        assertThat(avisar(carga)).isEqualTo(Resultado.PENDIENTE);
        assertThat(estado(carga)).isEqualTo("PENDIENTE_TIPO_CAMBIO");
    }

    @Test
    @DisplayName("una operacion en dolares no usa cotizacion y se mide aunque no haya ninguna")
    void enDolares() {
        UUID carga = confirmar("RECARGA", "1000.00", "USD", mediodia(0));
        assertThat(avisar(carga)).isEqualTo(Resultado.EVALUADA);
        assertThat(conQue(carga)).isEqualTo("1000.00 1.000000");
    }

    @Test
    @DisplayName(
            "una cotizacion del viernes cargada a mano mide las del viernes y las del fin de semana, y el conteo baja a cero")
    void unaManualMideLasPendientes() {
        var consulta = new ConsultarFormulariosDeOperaciones(
                new Datos(dsl),
                new FormulariosDeOperacionesRepositorio(),
                new MedicionCorregidaRepositorio(),
                Reloj.delSistema(),
                35,
                5);
        var tesoreria = ContextoSesion.de(
                fixtura.usuario(), "TESORERIA", new Traza(UUID.randomUUID().toString()));
        avisar(confirmar("RECARGA", "70.00", "BOB", mediodia(-11)));
        avisar(confirmar("RECARGA", "140.00", "BOB", mediodia(-11)));
        avisar(confirmar("RECARGA", "210.00", "BOB", mediodia(-10)));
        avisar(confirmar("RECARGA", "10.00", "USD", mediodia(-11)));
        List<DiaSinCotizacion> antes = transaccion.execute(t -> consulta.sinCotizacion(tesoreria));
        assertThat(antes)
                .containsExactly(
                        new DiaSinCotizacion(DIA.minusDays(11), 2), new DiaSinCotizacion(DIA.minusDays(10), 1));

        cotizacion(DIA.minusDays(11).toString(), "7.00");
        puestaAlDia().ejecutar();

        List<DiaSinCotizacion> despues = transaccion.execute(t -> consulta.sinCotizacion(tesoreria));
        assertThat(despues).isEmpty();
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.operacion_evaluada_uif WHERE cotizacion_fuente = 'MANUAL' AND cotizacion_fecha = ?",
                        DIA.minusDays(11)))
                .isEqualTo(3);
    }
}
