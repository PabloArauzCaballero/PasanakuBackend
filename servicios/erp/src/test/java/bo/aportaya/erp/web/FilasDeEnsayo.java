package bo.aportaya.erp.web;

import bo.aportaya.erp.aplicacion.FilasDeErp;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** Filas sinteticas de los listados, para las pruebas del contrato. */
final class FilasDeEnsayo {

    private FilasDeEnsayo() {}

    static FilasDeErp.Factura factura(UUID id, UUID otro) {
        return new FilasDeErp.Factura(
                id,
                "F-1",
                otro,
                "Imprenta SRL",
                Optional.empty(),
                LocalDate.of(2026, 3, 1),
                LocalDate.of(2026, 3, 31),
                "PAGADA_PARCIAL",
                bob("1000.00"),
                bob("400.25"),
                bob("599.75"),
                false,
                true,
                false,
                true,
                false,
                Optional.empty(),
                true,
                true,
                true,
                Optional.of(bob("115.04")),
                false,
                Optional.empty());
    }

    static FilasDeErp.CuentaPorCobrar cuenta(UUID id, UUID otro) {
        return new FilasDeErp.CuentaPorCobrar(
                id,
                "VENTA_SERVICIO",
                otro,
                Optional.of(otro),
                Optional.of("Cliente SA"),
                LocalDate.of(2026, 6, 30),
                "COBRADA_PARCIAL",
                bob("500.00"),
                bob("120.40"),
                bob("0.00"),
                bob("379.60"),
                false,
                true,
                false,
                2,
                true);
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }
}
