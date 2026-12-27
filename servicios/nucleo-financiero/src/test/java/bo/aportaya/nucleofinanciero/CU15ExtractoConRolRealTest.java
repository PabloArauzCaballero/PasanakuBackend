package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-15 por HTTP, con {@code svc_nucleo_financiero}: la persona emite su extracto y nadie emite el de otra. */
class CU15ExtractoConRolRealTest extends BaseConRolReal {

    private final LocalDate hoy = LocalDate.now(Reloj.ZONA);

    private Http extracto(UUID quien, String rol, String... permisos) {
        return pedirComo(
                quien,
                rol,
                get("/billetera/{cuentaId}/extracto", billetera)
                        .param("desde", hoy.minusDays(30).toString())
                        .param("hasta", hoy.toString()),
                permisos);
    }

    private int rastros(UUID consultor) {
        return contar(
                "SELECT count(*)::int FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?",
                consultor,
                persona);
    }

    @Test
    @DisplayName(
            "cuadre: la persona emite su extracto, con saldo retenido y todo, y el total coincide con el cierre del dia")
    void elTitularEmiteElSuyo() {
        transaccion.execute(t -> retencionCU.retener(
                EntradaRetencion.simple(billetera, Dinero.de("250.00", Moneda.BOB), "DISPUTA"), contextoDe(persona)));
        // Lo retenido sigue siendo de la persona: el cierre guarda 750 disponibles y 250 retenidos, y el extracto dice
        // 1000.
        fixtura.cierreDelDia(billetera, hoy, new BigDecimal("750.00"), new BigDecimal("250.00"), 1);

        var r = extracto(persona, "PARTICIPANTE", "BILLETERA_VER");

        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        assertThat(r.json().path("saldoFinal").path("monto").asText()).isEqualTo("1000.00");
        assertThat(r.json().path("hashArchivo").asText()).hasSize(64);
        assertThat(rastros(persona)).isZero();
    }

    @Test
    @DisplayName("cuadre: el extracto de hoy, un dia que nadie cerro, sale igual por HTTP y dice que falta el cierre")
    void elDeHoySinCierre() {
        var r = pedirComo(
                persona,
                "PARTICIPANTE",
                get("/billetera/{cuentaId}/extracto", billetera)
                        .param("desde", hoy.toString())
                        .param("hasta", hoy.toString()),
                "BILLETERA_VER");

        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        assertThat(r.json().path("emitido").asBoolean()).isTrue();
        assertThat(r.json().path("diasSinCerrar").asBoolean()).isTrue();
        assertThat(r.json().path("saldoFinal").path("monto").asText()).isEqualTo("1000.00");
    }

    @Test
    @DisplayName("rechaza el extracto ajeno, y el de quien trae el permiso del personal deja su rastro de lectura")
    void nadieEmiteElAjeno() {
        fixtura.cierreDelDia(billetera, hoy, new BigDecimal("1000.00"), 1);
        UUID otra = fixtura.usuario();

        var ajeno = extracto(otra, "PARTICIPANTE", "BILLETERA_VER");
        assertThat(ajeno.estado()).as(ajeno.crudo()).isEqualTo(422);
        assertThat(ajeno.crudo()).doesNotContain("1000.00");
        // La sesion de una persona no llega a lo ajeno ni aunque traiga ese permiso.
        assertThat(extracto(otra, "PARTICIPANTE", "BILLETERA_VER", "BILLETERA_VER_TERCEROS")
                        .estado())
                .isEqualTo(422);
        assertThat(extracto(otra, "BACKOFFICE", "BILLETERA_VER").estado()).isEqualTo(422);
        assertThat(rastros(otra)).isZero();

        var delPersonal = extracto(otra, "BACKOFFICE", "BILLETERA_VER", "BILLETERA_VER_TERCEROS");
        assertThat(delPersonal.estado()).as(delPersonal.crudo()).isEqualTo(200);
        assertThat(rastros(otra)).isEqualTo(1);
    }
}
