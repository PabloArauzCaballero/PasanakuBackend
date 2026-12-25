package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.EntradaTablero;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.PuntoDeSerie;
import bo.aportaya.auditoria.infraestructura.EjecutorDeConsulta;
import bo.aportaya.auditoria.infraestructura.ReporteRepositorio;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-98 con el ROL REAL del servicio ({@code svc_auditoria}): el resto de las pruebas corre como el dueño de la base, que
 * ignora GRANT y politicas de fila. Datos sinteticos.
 */
class CUIndicadoresRolRealTest extends BaseDeAuditoria {

    private static <T> T comoServicio(Supplier<T> consulta) {
        return transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_auditoria");
            assertThat(dsl.fetchOne("SELECT current_user").get(0, String.class)).isEqualTo("svc_auditoria");
            return consulta.get();
        });
    }

    @Test
    @DisplayName("rol real · con svc_auditoria, el tablero lee valor, serie y variación, y calla lo"
            + " que está por debajo del mínimo")
    void tableroConElRolReal() {
        UUID def = fixtura.definicion("ROL_REAL_48", "RIESGO", "MENOR_ES_MEJOR", 5, "v1");
        fixtura.indicador(def, "ROL_REAL_48", "2048-01", "88.0000", null, 3, false);
        fixtura.indicador(def, "ROL_REAL_48", "2048-02", "10.0000", null, 40, false);
        fixtura.indicador(def, "ROL_REAL_48", "2048-03", "15.0000", null, 40, false);

        var marzo = comoServicio(() ->
                        tableroCU.ejecutar(new EntradaTablero("2048-03", "GLOBAL", Optional.empty(), 6), contexto()))
                .indicadores()
                .get(0);

        assertThat(marzo.valor()).contains(new BigDecimal("15.0000"));
        assertThat(marzo.variacionPeriodoAnterior()).contains(new BigDecimal("50.00"));
        assertThat(marzo.serie()).extracting(PuntoDeSerie::periodo).containsExactly("2048-02");
    }

    @Test
    @DisplayName("rol real · con svc_auditoria, el reporte de indicadores sembrado se puede leer y el"
            + " valor oculto no sale")
    void reporteConElRolReal() throws IOException {
        CU58SemillasTest.sembrar();
        UUID def = fixtura.definicion("ROL_REAL_47", "RIESGO", "MENOR_ES_MEJOR", 5, "v1");
        fixtura.indicador(def, "ROL_REAL_47", "2047-01", "77.0000", null, 3, false);
        var reporte = new ReporteRepositorio()
                .definicion(dsl, CU58SemillasTest.idDe("KPI_PLATAFORMA"))
                .orElseThrow();

        var filas = comoServicio(() -> new EjecutorDeConsulta(5)
                .correr(dsl, reporte.consultaBase(), reporte.esperados(), Map.of("periodo", "2047-01"))
                .filas());

        assertThat(filas).hasSize(1);
        assertThat(filas.get(0))
                .contains("ROL_REAL_47", "Oculto: menos de 5 casos")
                .doesNotContain("77.0000");
    }
}
