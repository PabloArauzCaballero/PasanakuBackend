package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.Indicador;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.PuntoDeSerie;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Detras;
import bo.aportaya.auditoria.dominio.PublicacionParaLasAreas.MotivoOculto;
import bo.aportaya.auditoria.dominio.Publico;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-098 · que ve cada publico: las areas, una publicacion por mes que no cambia; el libro, sus importes. Datos sinteticos. */
class CUOcultamientoDeIndicadoresTest extends BaseDeOcultamiento {

    private static void vale(Indicador i, String valor) {
        assertThat(i.valor()).hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo(valor));
        assertThat(i.oculto()).isEmpty();
    }

    @Test
    @DisplayName("importes: el libro ve el día con una sola persona; las áreas, solo el mes cerrado y con el mínimo")
    void importesDelDia() {
        llega("2044-02-01", "900.00", "BOB", 1);
        llega("2044-02-02", "900.00", "BOB", 50);
        llega("2044-02", "1800.00", "BOB", 5);
        llega("2044-03", "70.00", "BOB", 4);

        vale(ve(Publico.LIBRO, "2044-02-01"), "900");
        assertThat(ve(Publico.AREAS, "2044-02-01").oculto()).contains(MotivoOculto.SOLO_POR_MES);
        assertThat(ve(Publico.AREAS, "2044-02-02").oculto()).contains(MotivoOculto.SOLO_POR_MES);
        vale(ve(Publico.AREAS, "2044-02"), "1800");
        assertThat(ve(Publico.AREAS, "2044-03").oculto()).contains(MotivoOculto.POCAS_PERSONAS);
        assertThat(ve(Publico.AREAS, "2044-03").casos()).isEmpty();
        vale(ve(Publico.LIBRO, "2044-03"), "70");
    }

    @Test
    @DisplayName("tasas: ni las áreas ni el libro ven la de un día; las dos ven la del mes")
    void tasas() {
        llega("2044-02-01", "10", "PORCENTAJE", 50);
        llega("2044-02", "12", "PORCENTAJE", 50);

        for (Publico publico : Publico.values()) {
            assertThat(ve(publico, "2044-02-01").oculto()).contains(MotivoOculto.SOLO_POR_MES);
            vale(ve(publico, "2044-02"), "12");
        }
    }

    @Test
    @DisplayName("lo publicado no cambia: si después se corrige, el libro ve la corrección y las áreas el mismo número")
    void congelado() {
        llega("2044-02", "10.00", "BOB", 8);
        llega("2044-02", "12.00", "BOB", 9);
        vale(ve(Publico.LIBRO, "2044-02"), "12");
        assertThat(ve(Publico.LIBRO, "2044-02").corregido()).isTrue();
        vale(ve(Publico.AREAS, "2044-02"), "10");
        assertThat(ve(Publico.AREAS, "2044-02").corregido())
                .as("decirlo ya diría que algo cambió")
                .isFalse();

        // Tampoco si despues se quedo sin nada, ni si baja del minimo.
        llega("2044-02", "3.00", "BOB", 1);
        vale(ve(Publico.AREAS, "2044-02"), "10");
        calculo = OffsetDateTime.parse("2044-04-20T06:15:00Z");
        sinDatos("2044-02", "BOB");
        vale(ve(Publico.AREAS, "2044-02"), "10");
        assertThat(tablero(Publico.LIBRO, "2044-02")).noneMatch(i -> i.codigo().equals(codigo));
    }

    @Test
    @DisplayName("espera: mientras se recalcula cada noche no se publica; a la semana del cierre sale, ya corregido")
    void esperaALaSemana() {
        calculo = OffsetDateTime.parse("2044-03-01T06:15:00Z");
        llega("2044-02", "10.00", "BOB", 8);
        assertThat(ve(Publico.AREAS, "2044-02").oculto()).contains(MotivoOculto.TODAVIA_NO);
        vale(ve(Publico.LIBRO, "2044-02"), "10");

        calculo = OffsetDateTime.parse("2044-03-06T06:15:00Z");
        llega("2044-02", "12.00", "BOB", 9);
        assertThat(ve(Publico.AREAS, "2044-02").oculto()).contains(MotivoOculto.TODAVIA_NO);

        // La noche siguiente a la septima ya no llega el mes: alcanza con cualquier dia del mismo indicador.
        calculo = OffsetDateTime.parse("2044-03-08T06:15:00Z");
        llega("2044-03-07", "1.00", "BOB", 1);
        vale(ve(Publico.AREAS, "2044-02"), "12");
    }

    @Test
    @DisplayName(
            "fuera de plazo: un mes que pasó su semana con pocas personas no sale después, aunque lleguen cincuenta")
    void fueraDePlazo() {
        llega("2044-02", "10.00", "BOB", 2);
        calculo = OffsetDateTime.parse("2044-04-20T06:15:00Z");
        llega("2044-02", "500.00", "BOB", 50);

        assertThat(ve(Publico.AREAS, "2044-02").oculto()).contains(MotivoOculto.FUERA_DE_PLAZO);
        vale(ve(Publico.LIBRO, "2044-02"), "500");
    }

    @Test
    @DisplayName("solo para el libro: lo que combina saldos no lo ven las áreas ni por mes, aunque haya mil personas")
    void soloLibro() {
        llega("2044-02", "85", "PORCENTAJE", new Detras(1000L, true, HOLGADO), true);

        assertThat(ve(Publico.AREAS, "2044-02").oculto()).contains(MotivoOculto.SOLO_LIBRO);
        vale(ve(Publico.LIBRO, "2044-02"), "85");
    }

    @Test
    @DisplayName("la serie y la variación salen de lo publicado: ni el mes oculto ni la corrección aparecen")
    void serieYVariacion() {
        llega("2044-01", "10", "BOB", 8);
        llega("2044-02", "99", "BOB", 2);
        llega("2044-03", "10", "BOB", 8);
        llega("2044-04", "15", "BOB", 8);
        llega("2044-03", "77", "BOB", 8);

        // El primer mes que ve cada uno: el oculto no dice que existe.
        llega("2043-12", "4", "BOB", 1);
        assertThat(ve(Publico.AREAS, "2044-04").datosDesde()).contains("2044-01");
        assertThat(ve(Publico.LIBRO, "2044-04").datosDesde()).contains("2043-12");
        var marzo = ve(Publico.AREAS, "2044-03");
        assertThat(marzo.serie()).extracting(PuntoDeSerie::periodo).containsExactly("2044-01");
        assertThat(marzo.variacionPeriodoAnterior()).isEmpty();
        var abril = ve(Publico.AREAS, "2044-04");
        assertThat(abril.variacionPeriodoAnterior())
                .hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("50"));
        assertThat(abril.serie())
                .extracting(p -> p.valor().stripTrailingZeros().toPlainString())
                .containsExactly("10", "10");
    }

    @Test
    @DisplayName("un servicio que no cuenta personas no se publica, aunque diga cuarenta casos")
    void sinContar() {
        llega("2044-02", "10", "PORCENTAJE", Detras.SIN_CONTAR, false);

        assertThat(ve(Publico.AREAS, "2044-02").oculto()).contains(MotivoOculto.SIN_MEDIR);

        // Cuenta personas, pero no cuanto puso cada una: «todavía no» prometeria algo que no va a salir.
        llega("2044-03", "10", "BOB", new Detras(40L, false, null), false);
        assertThat(ve(Publico.AREAS, "2044-03").oculto()).contains(MotivoOculto.SIN_MEDIR);
    }

    @Test
    @DisplayName("dominancia: con cincuenta personas, si una puso casi todo el importe no sale; una tasa no se mide")
    void unaParteDomina() {
        llega("2044-01", "1000.00", "BOB", new Detras(50L, false, new BigDecimal("24.99")), false);
        llega("2044-02", "1000.00", "BOB", new Detras(50L, false, new BigDecimal("25.00")), false);
        llega("2044-03", "1000.00", "BOB", new Detras(50L, false, null), false);
        llega("2044-04", "12", "PORCENTAJE", new Detras(50L, false, null), false);

        assertThat(ve(Publico.AREAS, "2044-01").oculto()).contains(MotivoOculto.UNA_PARTE_DOMINA);
        assertThat(ve(Publico.AREAS, "2044-01").casos()).isEmpty();
        vale(ve(Publico.LIBRO, "2044-01"), "1000");
        vale(ve(Publico.AREAS, "2044-02"), "1000");
        assertThat(ve(Publico.AREAS, "2044-03").valor())
                .as("un importe sin medir no se muestra")
                .isEmpty();
        vale(ve(Publico.AREAS, "2044-04"), "12");
    }

    @Test
    @DisplayName("append-only: con el rol del servicio, lo publicado no se cambia ni se borra")
    void noSeCambia() {
        llega("2044-02", "10", "BOB", 8);

        for (String sentencia : new String[] {
            "DELETE FROM auditoria.indicador_publicado", "UPDATE auditoria.indicador_publicado SET valor = 1"
        }) {
            assertThatThrownBy(() -> transaccion.executeWithoutResult(t -> {
                        dsl.execute("SET LOCAL ROLE svc_auditoria");
                        dsl.execute(sentencia);
                    }))
                    .hasStackTraceContaining("permission denied");
        }
    }
}
