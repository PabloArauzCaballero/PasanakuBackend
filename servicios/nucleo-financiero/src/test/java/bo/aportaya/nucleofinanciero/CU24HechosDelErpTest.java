package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.dominio.HechoDelErp.Tipo;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-CTB-23 · cada hecho del ERP, un solo asiento, con sus cuentas y su dia. */
class CU24HechosDelErpTest extends BaseDeHechosDelErp {

    @Test
    @DisplayName("cuadre: una factura y su pago dejan el gasto, cero por pagar y la salida del banco propio, en su mes")
    void facturaYPago() {
        UUID enero = mes(1, "ABIERTO");
        UUID factura = UUID.randomUUID();
        UUID pago = UUID.randomUUID();
        recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(1), "1250.50", null));
        recibir(hecho(Tipo.PAGO_REGISTRADO, pago, enero(31), "1250.50", null));

        asentar(Tipo.FACTURA_APROBADA, factura);
        saldos("1250.50", "1250.50", "0.00");
        asentar(Tipo.PAGO_REGISTRADO, pago);

        saldos("1250.50", "0.00", "-1250.50");
        assertThat(asientosDe(factura)).containsExactly("CONFIRMADO " + enero(1));
        assertThat(asientosDe(pago)).containsExactly("CONFIRMADO " + enero(31));
        assertThat(mesesDe(factura)).containsExactly(enero);
        assertThat(mesesDe(pago)).containsExactly(enero);
    }

    @Test
    @DisplayName(
            "cuadre: la publicidad facturada es ingreso al abrir la cuenta; el cobro, aunque llegue antes, solo la baja")
    void publicidad() {
        mes(1, "ABIERTO");
        UUID abierta = UUID.randomUUID();
        UUID cobro = UUID.randomUUID();
        recibir(hecho(Tipo.COBRO_REGISTRADO, cobro, enero(20), "300.00", null));
        asentar(Tipo.COBRO_REGISTRADO, cobro);
        recibir(hecho(Tipo.CUENTA_ABIERTA, abierta, enero(10), "700.00", null));
        asentar(Tipo.CUENTA_ABIERTA, abierta);

        assertThat(fixtura.saldoDe(porCobrar)).isEqualByComparingTo("400.00");
        assertThat(fixtura.saldoDe(ingreso)).isEqualByComparingTo("700.00");
        assertThat(fixtura.saldoDe(banco)).isEqualByComparingTo("300.00");
    }

    @Test
    @DisplayName(
            "cuadre: la nota de credito es el inverso de la cuenta por su importe: baja el ingreso y lo que falta cobrar, una vez")
    void notaDeCredito() {
        mes(1, "ABIERTO");
        UUID abierta = UUID.randomUUID();
        UUID nota = UUID.randomUUID();
        recibir(hecho(Tipo.CUENTA_ABIERTA, abierta, enero(10), "700.00", null));
        asentar(Tipo.CUENTA_ABIERTA, abierta);
        var aviso = hecho(Tipo.NOTA_DE_CREDITO_EMITIDA, nota, enero(12), "700.00", null);
        assertThat(recibir(aviso)).isTrue();
        asentar(Tipo.NOTA_DE_CREDITO_EMITIDA, nota);
        assertThat(recibir(aviso)).isFalse();
        asentar(Tipo.NOTA_DE_CREDITO_EMITIDA, nota);

        assertThat(fixtura.saldoDe(porCobrar)).isEqualByComparingTo("0.00");
        assertThat(fixtura.saldoDe(ingreso)).isEqualByComparingTo("0.00");
        assertThat(asientosDe(nota)).containsExactly("CONFIRMADO " + enero(12));
        assertThat(rechazaLaBase(
                        "INSERT INTO nucleo_financiero.asiento_contable (fecha, glosa, origen_tipo, origen_id, estado) VALUES (now(), 'otro', 'NOTA_DE_CREDITO', ?, 'CONFIRMADO')",
                        nota))
                .contains("uq_asiento_contable_documento_erp");
    }

    @Test
    @DisplayName(
            "rechaza R-CTB-23: el mismo hecho otra vez, con otro evento, no asienta de nuevo; con otro importe, se rechaza")
    void repetido() {
        mes(1, "ABIERTO");
        UUID factura = UUID.randomUUID();
        var original = hecho(Tipo.FACTURA_APROBADA, factura, enero(5), "10.00", null);
        assertThat(recibir(original)).isTrue();
        asentar(Tipo.FACTURA_APROBADA, factura);

        assertThat(recibir(original)).isFalse();
        asentar(Tipo.FACTURA_APROBADA, factura);
        assertThatThrownBy(() -> recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(5), "10.01", null)))
                .isInstanceOf(IllegalArgumentException.class);

        saldos("10.00", "10.00", "0.00");
        assertThat(asientosDe(factura)).hasSize(1);
        assertThat(rechazaLaBase(
                        "INSERT INTO nucleo_financiero.asiento_contable (fecha, glosa, origen_tipo, origen_id, estado) VALUES (now(), 'otro', 'FACTURA_PROVEEDOR', ?, 'CONFIRMADO')",
                        factura))
                .contains("uq_asiento_contable_documento_erp");
    }

    @Test
    @DisplayName("concurrencia: dos replicas con el mismo hecho dejan un asiento")
    void dosALaVez() throws Exception {
        mes(1, "ABIERTO");
        UUID factura = UUID.randomUUID();
        var h = hecho(Tipo.FACTURA_APROBADA, factura, enero(5), "8.00", null);
        Callable<Boolean> replica = () -> {
            boolean nuevo = recibir(h);
            asentar(Tipo.FACTURA_APROBADA, factura);
            return nuevo;
        };
        try (var hilos = Executors.newFixedThreadPool(6)) {
            int nuevos = 0;
            for (var r : hilos.invokeAll(java.util.Collections.nCopies(6, replica))) {
                nuevos += r.get() ? 1 : 0;
            }
            assertThat(nuevos).isEqualTo(1);
        }
        assertThat(asientosDe(factura)).hasSize(1);
        saldos("8.00", "8.00", "0.00");
    }

    @Test
    @DisplayName("cuadre: el asiento nace con la hora de Bolivia, no con la de Londres")
    void diaDeBolivia() {
        mes(1, "ABIERTO");
        UUID factura = UUID.randomUUID();
        recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(1), "2.00", null));
        asentar(Tipo.FACTURA_APROBADA, factura);

        assertThat(dsl.fetchOne("SELECT fecha FROM nucleo_financiero.asiento_contable WHERE origen_id = ?", factura)
                        .get(0, OffsetDateTime.class)
                        .toInstant())
                .isEqualTo(enero(1).atStartOfDay(Reloj.ZONA).toInstant())
                .isNotEqualTo(enero(1).atStartOfDay(ZoneOffset.UTC).toInstant());
    }

    @Test
    @DisplayName("cuadre, invalido: la cuenta de gasto elegida se usa si es de egreso y de movimiento; si no, espera")
    void cuentaDeGastoElegida() {
        mes(1, "ABIERTO");
        UUID alquiler = fixtura.cuentaDeMovimiento(codigoCorto(), "EGRESO", "DEUDORA");
        UUID buena = UUID.randomUUID();
        UUID mala = UUID.randomUUID();
        recibir(hecho(Tipo.FACTURA_APROBADA, buena, enero(2), "9.00", alquiler));
        recibir(hecho(Tipo.FACTURA_APROBADA, mala, enero(2), "9.00", ingreso));

        asentar(Tipo.FACTURA_APROBADA, buena);
        quedaEnEspera(Tipo.FACTURA_APROBADA, mala, "cuenta de gasto");

        assertThat(fixtura.saldoDe(alquiler)).isEqualByComparingTo("9.00");
        saldos("0.00", "9.00", "0.00");
    }
}
