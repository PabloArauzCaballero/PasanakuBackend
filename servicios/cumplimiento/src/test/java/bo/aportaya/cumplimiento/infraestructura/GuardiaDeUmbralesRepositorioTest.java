package bo.aportaya.cumplimiento.infraestructura;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.SemillaDeUmbrales;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Sin umbrales vigentes con su norma el servicio no arranca fuera de desarrollo, y dice cual falta. */
class GuardiaDeUmbralesRepositorioTest {

    private static final LocalDate HOY = LocalDate.now(ZoneOffset.UTC);

    private final DSLContext dueno = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
    private final GuardiaDeUmbralesUif guardia = new GuardiaDeUmbralesUif(
            DSL.using(ComoElServicio.conRol("svc_cumplimiento"), SQLDialect.POSTGRES), Reloj.delSistema());

    @AfterEach
    void apagar() {
        SemillaDeUmbrales.descargar();
    }

    @Test
    @DisplayName("correcto: con la semilla arranca")
    void conLaSemilla() {
        SemillaDeUmbrales.encender();
        assertThatCode(() -> guardia.verificar(HOY)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("rechaza: sin ningun umbral nombra los cinco que faltan y no propone un importe")
    void sinNinguno() {
        SemillaDeUmbrales.apagar();
        assertThatThrownBy(() -> guardia.verificar(HOY))
                .hasMessageContaining("PCC-01 CARGA_BILLETERA acumulado")
                .hasMessageContaining("PCC-01 RETIRO_BILLETERA acumulado")
                .hasMessageContaining("ROG-03 TRANSFERENCIA_BILLETERA acumulado")
                .hasMessageContaining("ROG-03 ELECTRONICA por operacion")
                .hasMessageContaining("ROG-03 ELECTRONICA acumulado")
                .hasMessageNotContaining("1000");
    }

    @Test
    @DisplayName("rechaza: uno vencido cuenta como faltante, y solo ese")
    void vencido() {
        SemillaDeUmbrales.encender();
        dueno.execute(
                """
                UPDATE catalogo.umbral_reporte_uif SET vigente_desde = current_date - 9, vigente_hasta = current_date - 2
                 WHERE activo AND concepto_operacion = 'RETIRO_BILLETERA'
                """);
        assertThatThrownBy(() -> guardia.verificar(HOY))
                .hasMessageContaining("RETIRO_BILLETERA")
                .hasMessageNotContaining("CARGA_BILLETERA");
    }
}
