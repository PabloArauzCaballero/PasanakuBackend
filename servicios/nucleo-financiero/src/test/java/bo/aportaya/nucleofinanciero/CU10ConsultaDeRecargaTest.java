package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo.SalidaSolicitud;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRecarga;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.CobroQr;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** H4.S1.M2 · la orden de recarga por id contra PostgreSQL real: titular, tercero (BOLA), inexistente, QR segun estado. */
class CU10ConsultaDeRecargaTest extends BaseDeBilletera {

    private static final String ESTANDAR = "ESTANDAR";

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private ConsultarRecarga consulta() {
        return new ConsultarRecarga(
                new Datos(dsl),
                new OrdenRecargaRepositorio(),
                new CuentaBilleteraRepositorio(),
                new bo.aportaya.nucleofinanciero.infraestructura.RecargaSinAcreditarRepositorio());
    }

    private UUID billetera() {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("RECARGA", ESTANDAR, "MES", new BigDecimal("10000.00"), null);
        return fixtura.billetera(fixtura.usuario(), ESTANDAR, BigDecimal.ZERO);
    }

    private SalidaSolicitud pedir(UUID cuenta, ContextoSesion ctx) {
        SalidaSolicitud salida = transaccion.execute(e -> recargaCU.solicitar(
                new SolicitudDeRecarga(
                        "consulta-" + UUID.randomUUID(),
                        cuenta,
                        Dinero.de("200.00", Moneda.BOB),
                        Dinero.de("0.00", Moneda.BOB),
                        "QR",
                        Optional.empty()),
                ctx));
        transaccion.execute(e -> {
            new OrdenRecargaRepositorio()
                    .guardarQr(dsl, salida.ordenRecargaId(), new CobroQr("QR-SINTETICO-1", "PRUEBA"));
            return null;
        });
        return salida;
    }

    @Test
    @DisplayName(
            "Dado el titular de una orden de recarga pendiente · Cuando consulta su orden · Entonces ve su estado, su vencimiento y el QR guardado")
    void titularVeSuOrden() {
        UUID cuenta = billetera();
        ContextoSesion ctx = contextoDe(fixtura.titular(cuenta));
        SalidaSolicitud orden = pedir(cuenta, ctx);

        var vista = transaccion.execute(e -> consulta().ver(orden.ordenRecargaId(), ctx));

        assertThat(vista.estado()).isEqualTo("PENDIENTE");
        assertThat(vista.acreditara().monto()).isEqualByComparingTo("200.00");
        assertThat(vista.qr())
                .hasValueSatisfying(qr -> assertThat(qr.contenido()).isEqualTo("QR-SINTETICO-1"));
    }

    @Test
    @DisplayName(
            "Dada una orden de recarga que ya no está pendiente · Cuando su titular la consulta · Entonces la ve sin QR")
    void expiradaSinQr() {
        UUID cuenta = billetera();
        ContextoSesion ctx = contextoDe(fixtura.titular(cuenta));
        SalidaSolicitud orden = pedir(cuenta, ctx);
        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_recarga SET estado = 'EXPIRADA' WHERE id = ?", orden.ordenRecargaId());

        var vista = transaccion.execute(e -> consulta().ver(orden.ordenRecargaId(), ctx));

        assertThat(vista.estado()).isEqualTo("EXPIRADA");
        assertThat(vista.qr()).isEmpty();
    }

    @Test
    @DisplayName("rechaza que un tercero vea la orden: recibe el mismo 404 que una orden inexistente")
    void terceroNoLaVe() {
        UUID cuenta = billetera();
        ContextoSesion dueno = contextoDe(fixtura.titular(cuenta));
        SalidaSolicitud orden = pedir(cuenta, dueno);
        ContextoSesion tercero =
                contextoDe(fixtura.titular(fixtura.billetera(fixtura.usuario(), ESTANDAR, BigDecimal.ZERO)));

        assertThatThrownBy(() -> transaccion.execute(e -> consulta().ver(orden.ordenRecargaId(), tercero)))
                .isInstanceOf(ConsultarRecarga.RecargaNoEncontrada.class)
                .hasMessageNotContaining("200");
    }

    @Test
    @DisplayName("rechaza una orden inexistente con el 404 del contrato")
    void inexistente() {
        ContextoSesion ctx = contextoDe(fixtura.titular(billetera()));

        assertThatThrownBy(() -> transaccion.execute(e -> consulta().ver(UUID.randomUUID(), ctx)))
                .isInstanceOf(ConsultarRecarga.RecargaNoEncontrada.class);
    }
}
