package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaPago;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-103 · Lo que la base y el caso de uso rechazan. */
class CU103RechazosTest extends EscenarioDeFactura {

    @Test
    @DisplayName("rechaza por R-AUD-01")
    void rechazaRAUD01() {
        var registrada = aprobada(factura("F-A01-" + anio, "1200.00", enPeriodo(1)));

        // La factura es append-only: ni su monto ni su aprobacion se reescriben, y no
        // se borra. Una factura editable no prueba nada de lo que se pago.
        assertThat(rechazaLaBase("UPDATE erp.factura_proveedor SET monto = 1 WHERE id = ?", registrada.facturaId()))
                .contains("R-AUD-01");
        assertThat(rechazaLaBase("DELETE FROM erp.factura_proveedor WHERE id = ?", registrada.facturaId()))
                .contains("R-AUD-01");

        var pago = transaccion.execute(t -> facturaCU.pagar(
                new EntradaPago(
                        registrada.facturaId(),
                        new BigDecimal("400.00"),
                        "BOB",
                        "TRANSFERENCIA",
                        comprobante(),
                        UUID.randomUUID()),
                tesoreria));
        assertThat(pago.montoPagado()).isEqualByComparingTo("400.00");
        assertThat(rechazaLaBase(
                        "DELETE FROM erp.pago_a_proveedor WHERE factura_proveedor_id = ?", registrada.facturaId()))
                .contains("R-AUD-01");
    }

    @Test
    @DisplayName("rechaza por R-AUD-05")
    void rechazaRAUD05() {
        var registrada = aprobada(factura("F-A05-" + anio, "800.00", enPeriodo(1)));
        transaccion.execute(t -> facturaCU.pagar(
                new EntradaPago(
                        registrada.facturaId(),
                        new BigDecimal("800.00"),
                        "BOB",
                        "TRANSFERENCIA",
                        comprobante(),
                        UUID.randomUUID()),
                tesoreria));

        // Alta y pago dejan su evento en la misma transaccion que la fila: el rastro no
        // depende de que despues alguien se acuerde de escribirlo.
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM erp.evento_dominio
                         WHERE tipo = 'erp.factura_proveedor_registrada' AND agregado_id = ?
                            OR tipo = 'erp.pago_a_proveedor_registrado' AND payload->>'facturaId' = ?
                        """,
                        registrada.facturaId(),
                        registrada.facturaId().toString()))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("rechaza por R-AUD-06")
    void rechazaRAUD06() {
        var registrada = aprobada(factura("F-A06-" + anio, "500.00", enPeriodo(1)));
        transaccion.execute(t -> facturaCU.pagar(
                new EntradaPago(
                        registrada.facturaId(),
                        new BigDecimal("500.00"),
                        "BOB",
                        "TRANSFERENCIA",
                        comprobante(),
                        UUID.randomUUID()),
                tesoreria));

        // Quien aprobo y quien autorizo quedan escritos, y son personas distintas.
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM erp.factura_proveedor f
                          JOIN erp.pago_a_proveedor p ON p.factura_proveedor_id = f.id
                          JOIN erp.aprobacion_factura_proveedor a ON a.factura_proveedor_id = f.id
                         WHERE f.id = ? AND a.aprobada_por <> f.registrada_por
                           AND p.autorizado_por NOT IN (a.aprobada_por, f.registrada_por)
                        """,
                        registrada.facturaId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza por R-CTB-01")
    void rechazaRCTB01() {
        // La factura de un mes cerrado se carga, pero su asiento no entra en ese mes: el mes ya se cuadro y firmo.
        UUID caja = fixtura.cuenta("1101-R" + anio, "ACTIVO", "DEUDORA");
        UUID gasto = fixtura.cuenta("5101-R" + anio, "EGRESO", "DEUDORA");
        periodoCU.cerrarPeriodo(
                new bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo.EntradaCierre(idDelPeriodo(1), "Cierre"),
                aprobador);
        aprobada(factura("F-C01-" + anio, "300.00", enPeriodo(1)));

        assertThatThrownBy(() -> fixtura.asiento(idDelPeriodo(1), gasto, caja, "300.00", aprobador.usuarioId()))
                .satisfies(e -> assertThat(raizDe(e)).contains("R-CTB-01"));
    }

    @Test
    @DisplayName("rechaza por R-CTB-04")
    void rechazaRCTB04() {
        String numero = "F-C04-" + anio;
        aprobada(factura(numero, "1000.00", enPeriodo(1)));

        // Un proveedor no emite dos veces el mismo numero de factura; si aparece dos
        // veces, una de las dos es un pago repetido esperando ocurrir.
        assertThatThrownBy(() -> aprobada(factura(numero, "1000.00", enPeriodo(1))))
                .satisfies(e -> assertThat(raizDe(e)).contains("ya tiene registrada la factura"));

        // El vencimiento no puede ser anterior a la emision.
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.factura_proveedor
                            (tercero_comercial_id, numero_factura, fecha_emision, fecha_vencimiento,
                             monto, moneda, monto_pagado, estado, registrada_por)
                        VALUES (?, ?, current_date, current_date - 5, 100, 'BOB', 0, 'REGISTRADA', ?)
                        """,
                        proveedor,
                        "F-C04B-" + anio,
                        aprobador.usuarioId()))
                .contains("ck_factura_proveedor_vencimiento");

        // Y el saldo nunca queda negativo: no se paga mas de lo facturado.
        var registrada = aprobada(factura("F-C04C-" + anio, "600.00", enPeriodo(1)));
        assertThatThrownBy(() -> transaccion.execute(t -> facturaCU.pagar(
                        new EntradaPago(
                                registrada.facturaId(),
                                new BigDecimal("700.00"),
                                "BOB",
                                "TRANSFERENCIA",
                                comprobante(),
                                UUID.randomUUID()),
                        tesoreria)))
                .satisfies(e -> assertThat(raizDe(e)).contains("excede el saldo pendiente"));
    }

    @Test
    @DisplayName("rechaza por R-CTB-05")
    void rechazaRCTB05() {
        var registrada = aprobada(factura("F-C05-" + anio, "1500.00", enPeriodo(1)));

        // Cuatro ojos sobre el egreso: quien aprobo la factura no autoriza su pago. Con
        // uno solo, aprobar y pagarse a si mismo es un unico movimiento de raton.
        assertThatThrownBy(() -> transaccion.execute(t -> facturaCU.pagar(
                        new EntradaPago(
                                registrada.facturaId(),
                                new BigDecimal("1500.00"),
                                "BOB",
                                "TRANSFERENCIA",
                                comprobante(),
                                UUID.randomUUID()),
                        aprobador)))
                .satisfies(e -> assertThat(raizDe(e)).contains("R-CTB-05"));
    }

    @Test
    @DisplayName("Dado una factura aprobada, cuando se paga cero, entonces se rechaza y no queda pago")
    void unPagoSinImporteSeRechaza() {
        var registrada = aprobada(factura("F-C10-" + anio, "100.00", enPeriodo(1)));
        for (String monto : List.of("0.00", "-1.00", "10.001")) {
            assertThatThrownBy(() -> transaccion.execute(t -> facturaCU.pagar(
                            new EntradaPago(
                                    registrada.facturaId(),
                                    new BigDecimal(monto),
                                    "BOB",
                                    "TRANSFERENCIA",
                                    comprobante(),
                                    UUID.randomUUID()),
                            tesoreria)))
                    .hasMessageContaining("mayor que cero");
        }
        assertThat(contar(
                        "SELECT count(*)::int FROM erp.pago_a_proveedor WHERE factura_proveedor_id = ?",
                        registrada.facturaId()))
                .isZero();
    }

    @Test
    @DisplayName("rechaza por R-SEG-04")
    void rechazaRSEG04() {
        // La misma segregacion, vista desde la base y no desde el caso de uso: el
        // trigger la sostiene aunque alguien escriba el pago por fuera.
        var registrada = aprobada(factura("F-S04-" + anio, "2000.00", enPeriodo(1)));

        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.pago_a_proveedor
                            (factura_proveedor_id, monto, moneda, forma_pago, numero_comprobante, fecha_pago, autorizado_por)
                        VALUES (?, 2000, 'BOB', 'TRANSFERENCIA', gen_random_uuid()::text, current_date, ?)
                        """,
                        registrada.facturaId(),
                        aprobador.usuarioId()))
                .contains("R-CTB-05");
    }

    @Test
    @DisplayName("rechaza por R-CTB-05: el autorizante es el sujeto de la sesion y el cuerpo no puede dictarlo")
    void rechazaAutorizanteQueNoEsLaSesion() {
        var registrada = aprobada(factura("F-C05B-" + anio, "900.00", enPeriodo(1)));
        var pago = new EntradaPago(
                registrada.facturaId(),
                new BigDecimal("900.00"),
                "BOB",
                "TRANSFERENCIA",
                comprobante(),
                UUID.randomUUID());

        // EntradaPago ya no trae `autorizadoPor`: no hay campo por el cual un cliente pueda
        // nombrar a otra persona. Quien aprobo no se libra de R-CTB-05 cambiando un dato.
        assertThatThrownBy(() -> transaccion.execute(t -> facturaCU.pagar(pago, aprobador)))
                .satisfies(e -> assertThat(raizDe(e)).contains("R-CTB-05"));
        assertThat(contar(
                        "SELECT count(*)::int FROM erp.pago_a_proveedor WHERE factura_proveedor_id = ?",
                        registrada.facturaId()))
                .isZero();

        // Pagado por otra sesion: el actor que queda escrito (fila y evento) es el de esa sesion.
        transaccion.execute(t -> facturaCU.pagar(pago, tesoreria));
        assertThat(contar(
                        "SELECT count(*)::int FROM erp.pago_a_proveedor WHERE factura_proveedor_id = ? AND autorizado_por = ?",
                        registrada.facturaId(),
                        tesoreria.usuarioId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM erp.evento_dominio WHERE tipo = 'erp.pago_a_proveedor_registrado' AND payload->>'facturaId' = ? AND payload->>'autorizadoPor' = ?",
                        registrada.facturaId().toString(),
                        tesoreria.usuarioId().toString()))
                .isEqualTo(1);
    }
}
