package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo.EntradaTransferencia;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMovimientosBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ExtractoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.MovimientoBilleteraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-13 · la lista de movimientos dice que fue cada renglon, igual que el extracto. Datos sinteticos. */
class CU13DescripcionDeMovimientoTest extends BaseDeBilletera {

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    @Test
    @DisplayName("rls: cada persona lee la frase de su renglon de una transferencia, con el concepto escrito")
    void laTransferenciaSeLeeDeLosDosLados() {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("TRANSFERENCIA", "ESTANDAR", "MES", new BigDecimal("100000.00"), null);
        UUID ana = fixtura.usuario();
        UUID beto = fixtura.usuario();
        UUID deAna = fixtura.billetera(ana, "ESTANDAR", new BigDecimal("100.00"));
        UUID deBeto = fixtura.billetera(beto, "ESTANDAR", new BigDecimal("0.00"));
        transaccion.execute(t -> transferenciaCU.ejecutar(
                new EntradaTransferencia(
                        "desc-" + ana,
                        deAna,
                        deBeto,
                        Dinero.de("10.00", Moneda.BOB),
                        "almuerzo",
                        Optional.empty(),
                        Optional.empty()),
                contextoDe(ana)));
        var movimientos = new ConsultarMovimientosBilletera(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new MovimientoBilleteraRepositorio(),
                new ExtractoRepositorio(),
                Reloj.delSistema(),
                50);

        var enviada = transaccion.execute(t -> movimientos.ejecutar(deAna, 5, contextoDe(ana), false));
        var recibida = transaccion.execute(t -> movimientos.ejecutar(deBeto, 5, contextoDe(beto), false));

        assertThat(enviada.movimientos().get(0).descripcion()).isEqualTo("Transferencia enviada: almuerzo");
        assertThat(recibida.movimientos().get(0).descripcion()).isEqualTo("Transferencia recibida: almuerzo");
    }
}
