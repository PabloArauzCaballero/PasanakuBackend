package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio.EntradaCuenta;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ErrorDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.Representa;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S6.M3–M5 (CU-149) contra PostgreSQL real: los rechazos del retiro del socio (segundo factor, saldo, cuenta del
 * negocio no habilitada, rol y bandera) y la lista de retiros. Mismos dobles declarados que {@link CU149RetiroDelSocioTest}.
 */
class CU149RetiroRechazosTest extends BaseDeRetiroDeSocio {

    @Test
    @DisplayName("rechaza sin step-up 422 AP-CU11-02; step-up invalido AP-CU11-07; mas que el disponible AP-CU11-01")
    void segundoFactorYSaldo() {
        cuentaLista();
        assertThatThrownBy(() -> retirar(retirosCU, "10.00", null, "a1"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-02"));
        assertThatThrownBy(() -> retirar(retirosCU, "10.00", "jwt-ajeno-o-ya-usado-xxxxx", "a2"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-07"));
        assertThatThrownBy(() -> retirar("1000.01", "a3"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-01"));
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?",
                        cuentaDelSocio))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza el retiro del socio sin segundo factor en todo monto, sin umbral: 0.01, el maximo disponible y evidencia en blanco")
    void segundoFactorSinUmbral() {
        cuentaLista();
        for (String monto : new String[] {"0.01", "10.00", "1000.00"}) {
            assertThatThrownBy(() -> retirar(retirosCU, monto, null, "u-nulo-" + monto))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-02"));
            assertThatThrownBy(() -> retirar(retirosCU, monto, "   ", "u-blanco-" + monto))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-02"));
        }
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?",
                        cuentaDelSocio))
                .isZero();
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.retencion_saldo WHERE cuenta_billetera_id = ?",
                        cuentaDelSocio))
                .isZero();
    }

    @Test
    @DisplayName("rechaza cuenta sin verificar 409 AP-CU149-03; en enfriamiento 422 AP-CU11-03; sin cuenta 409")
    void cuentaDelNegocioNoHabilitada() {
        assertThatThrownBy(() -> retirar("10.00", "b0"))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU149-03"));

        var operador = contextoDe(usuario());
        cuentaCU.registrar(
                socio,
                new EntradaCuenta("Banco Sintetico", numeroSintetico(), "Comercial Sintetica S.R.L.", "1020304050"),
                UUID.randomUUID().toString(),
                QuienOpera.OPERADOR,
                "token-sintetico",
                operador);
        assertThatThrownBy(() -> retirar("10.00", "b1"))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU149-03"));

        cuentaCU.verificar(socio, true, UUID.randomUUID().toString(), contextoDe(usuario()));
        assertThatThrownBy(() -> retirar("10.00", "b2"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-03"));
    }

    @Test
    @DisplayName("Dado un usuario VENTAS del socio · Cuando intenta retirar · Entonces recibe 403 AP-CU149-02")
    void ventasNoRetira() {
        cuentaLista();
        representacion.veredicto.set(new Representa(RolDelSocio.VENTAS, "ACTIVO"));
        assertThatThrownBy(() -> retirar("10.00", "c1"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU149-02"));
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.retencion_saldo WHERE cuenta_billetera_id = ?",
                        cuentaDelSocio))
                .isZero();
    }

    @Test
    @DisplayName("Dada la bandera de retiros del socio apagada · Cuando el ADMIN intenta retirar · Entonces recibe 409"
            + " AP-CU149-01 y nada se retiene")
    void banderaApagada() {
        cuentaLista();
        representacion.veredicto.set(new Representa(RolDelSocio.ADMIN, "ACTIVO"));
        int antes = representacion.consultas.get();
        assertThatThrownBy(() -> retirar(retiros(false), "10.00", STEP_UP_VALIDO, "c2"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU149-01"));
        assertThat(representacion.consultas.get()).isEqualTo(antes);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.retencion_saldo WHERE cuenta_billetera_id = ?",
                        cuentaDelSocio))
                .isZero();
    }

    @Test
    @DisplayName("Dada una cuenta del negocio registrada hace menos de 72 horas · Cuando el ADMIN intenta retirar ·"
            + " Entonces recibe 422 AP-CU11-03")
    void cuentaEnEnfriamiento() {
        var operador = contextoDe(usuario());
        cuentaCU.registrar(
                socio,
                new EntradaCuenta("Banco Sintetico", numeroSintetico(), "Comercial Sintetica S.R.L.", "1020304050"),
                UUID.randomUUID().toString(),
                QuienOpera.OPERADOR,
                "token-sintetico",
                operador);
        cuentaCU.verificar(socio, true, UUID.randomUUID().toString(), contextoDe(usuario()));

        assertThatThrownBy(() -> retirar("10.00", "e1"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU11-03"));
    }

    @Test
    @DisplayName("rechaza retirar a una cuenta sin verificar (R-DES-02): 409 AP-CU149-03 y nada se retiene")
    void cuentaSinVerificarNoRecibe() {
        var operador = contextoDe(usuario());
        cuentaCU.registrar(
                socio,
                new EntradaCuenta("Banco Sintetico", numeroSintetico(), "Comercial Sintetica S.R.L.", "1020304050"),
                UUID.randomUUID().toString(),
                QuienOpera.OPERADOR,
                "token-sintetico",
                operador);

        assertThatThrownBy(() -> retirar("10.00", "e2"))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU149-03"));
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.retencion_saldo WHERE cuenta_billetera_id = ?",
                        cuentaDelSocio))
                .isZero();
    }

    @Test
    @DisplayName("rechaza una segunda cuenta de billetera del mismo socio y moneda (R-BIL-34): la base lo impide")
    void unaCuentaDeSocioPorMoneda() {
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO nucleo_financiero.cuenta_billetera
                            (id, numero_cuenta, tipo, socio_comercial_id, politica_billetera_id, cuenta_contable_id,
                             moneda, estado, nivel_debida_diligencia, permite_saldo_negativo, fecha_apertura)
                        SELECT ?, 'SOC-DUP-' || substr(id::text, 1, 8), tipo, socio_comercial_id,
                               politica_billetera_id, cuenta_contable_id, moneda, estado, nivel_debida_diligencia,
                               permite_saldo_negativo, fecha_apertura
                        FROM nucleo_financiero.cuenta_billetera WHERE id = ?
                        """,
                        UUID.randomUUID(),
                        cuentaDelSocio))
                .hasMessageContaining("uq_cuenta_billetera_socio_moneda");
    }

    @Test
    @DisplayName("cuadre M5 · listar: del mas nuevo al mas viejo, cursor estable; VENTAS ve; ATENCION 403 AP-CU148-01")
    void listar() {
        cuentaLista();
        for (int i = 1; i <= 3; i++) {
            retirar(i + "0.00", UUID.randomUUID().toString());
        }
        representacion.veredicto.set(new Representa(RolDelSocio.VENTAS, "ACTIVO"));
        var p1 = retirosCU.listar(socio, 2, Optional.empty(), admin);
        var p2 = retirosCU.listar(socio, 2, p1.proximoCursor(), admin);

        assertThat(p1.items()).hasSize(2);
        assertThat(p2.items()).hasSize(1);
        assertThat(p2.proximoCursor()).isEmpty();
        assertThat(p1.items().get(0).monto()).isEqualByComparingTo("30.00");
        assertThat(p2.items().get(0).monto()).isEqualByComparingTo("10.00");
        assertThat(p1.items().get(0).destinoEnmascarado().orElseThrow()).startsWith("****");
        assertThat(p1.items().get(0).costo()).isEqualByComparingTo("0.00");

        representacion.veredicto.set(new Representa(RolDelSocio.ATENCION, "ACTIVO"));
        assertThatThrownBy(() -> retirosCU.listar(socio, 2, Optional.empty(), admin))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU148-01"));
    }

    @Test
    @DisplayName(
            "rechaza el retiro de 0.00 en el caso de uso (limite del contrato, H4 de R0): 400 sin orden ni retencion")
    void retiroDeCero() {
        cuentaLista();
        int ordenes = contar(
                "SELECT count(*) FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?", cuentaDelSocio);

        assertThatThrownBy(() -> retirar("0.00", UUID.randomUUID().toString()))
                .isInstanceOf(jakarta.validation.ConstraintViolationException.class)
                .hasMessageStartingWith("monto:");
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?",
                        cuentaDelSocio))
                .isEqualTo(ordenes);
        assertThat(retirar("0.01", UUID.randomUUID().toString()).salida().estado())
                .isEqualTo("AUTORIZADA");
    }
}
