package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.socios.aplicacion.AsentarEnElMayorLoDelSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AsentarEnElMayorLoDelSocio.EventoRecibido;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AsentarEnElMayorLoDelSocio.Resultado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Los niveles LIMITE e INVALIDO del consumidor contable del socio (regla 65): lo que el contrato debe rechazar o ignorar. */
class CU148MayorDelSocioRechazosTest extends BaseDeMayorDelSocio {

    private static final String PAGO = AsentarEnElMayorLoDelSocio.PAGO_AL_SOCIO;

    @Test
    @DisplayName(
            "Dada una venta sin socio y otra a un socio por 99.99 BOB con comisión 3.34 · Cuando el consumidor contable procesa sus eventos · Entonces la venta sin socio, que ya nació con el suyo, no recibe otro y la del socio cuadra sin residuo")
    void limites() {
        TARIFA.set(Optional.of(Dinero.cero(Moneda.BOB)));
        UUID persona = usuario();
        UUID comprador = billetera(persona, "500.00");
        UUID sinSocio = retenerCompra(persona, comprador, "10.00", UUID.randomUUID(), Optional.empty());
        UUID txSinSocio = transaccion
                .execute(t -> pagoCU().pagar(sinSocio, "pago-" + sinSocio, comoServicio("SERVICIO_PUBLICIDAD")))
                .transaccionId();
        var ajeno = consumir(UUID.randomUUID(), PAGO, eventoDeBandeja(PAGO, "transaccionId", txSinSocio));
        assertThat(ajeno.resultado()).isEqualTo(Resultado.SIN_SOCIO);
        assertThat(asientosDe(txSinSocio)).isEqualTo(1);

        TARIFA.set(Optional.of(Dinero.de("3.34", Moneda.BOB)));
        UUID tx = ventaLiberada(persona, comprador, socio, "99.99");
        var salida = consumir(UUID.randomUUID(), PAGO, eventoDeBandeja(PAGO, "transaccionId", tx));
        String lineas = lineas(salida.asientoId().orElseThrow());
        assertThat(lineas).contains("2.3.02 HABER 96.65", "ING HABER 3.34").endsWith("SUMA debe=99.99 haber=99.99");
        System.out.println("LIMITE | venta sin socio -> " + ajeno.resultado()
                + " (ya tenia el suyo) | importe impar 99.99 con comision"
                + " 3.34 (no hay division: aliado = precio - comision, asi que no queda residuo que repartir)"
                + lineas);
    }

    @Test
    @DisplayName(
            "Dada una billetera de socio sin cuenta del plan de cuentas · Cuando el consumidor contable procesa el pago al socio · Entonces rechaza el evento sin marcarlo y el reproceso lo asienta cuando la cuenta existe")
    void sinCuentaDelPlan() {
        UUID persona = usuario();
        UUID tx = ventaLiberada(persona, billetera(persona, "500.00"), socio, "50.00");
        var ev = eventoDeBandeja(PAGO, "transaccionId", tx);
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = NULL WHERE id = ?", cuentaDelSocio);
        UUID eventoId = UUID.randomUUID();
        assertThatThrownBy(() -> consumir(eventoId, PAGO, ev))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(codigo(e)).contains("CU24-02"));
        assertThat(contar("SELECT count(*) FROM nucleo_financiero.evento_consumido WHERE id_evento = ?", eventoId))
                .isZero();
        assertThat(asientosDe(tx)).isZero();
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = ? WHERE id = ?",
                ctbObligacion,
                cuentaDelSocio);
        assertThat(consumir(eventoId, PAGO, ev).resultado()).isEqualTo(Resultado.ASENTADO);
        System.out.println(
                "INVALIDO | billetera del socio sin cuenta del plan -> AP-CU24-02, evento NO consumido, 0 asientos;"
                        + " con la cuenta declarada, el reproceso del MISMO event_id -> ASENTADO");
    }

    @Test
    @DisplayName(
            "Dada una entrada inválida: comprador sin cuenta lógica, transacción inexistente, evento ajeno o reversa antes del asiento · Cuando el consumidor contable la procesa · Entonces la rechaza con AP-CU24-02, AP-CU24-07 o AP-CU24-06 y no marca el evento si es reintentable")
    void entradasInvalidas() {
        UUID persona = usuario();
        UUID tx = ventaLiberada(persona, billetera(persona, "500.00"), socio, "50.00");
        var ev = eventoDeBandeja(PAGO, "transaccionId", tx);
        assertThatThrownBy(() -> transaccion.execute(t -> asentador((l, m) -> Optional.empty())
                        .procesar(new EventoRecibido(UUID.randomUUID(), PAGO, UUID.randomUUID(), ev))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(codigo(e)).contains("CU24-02"));
        var inexistente =
                JSON.createObjectNode().put("transaccionId", UUID.randomUUID().toString());
        assertThatThrownBy(() -> consumir(UUID.randomUUID(), PAGO, inexistente))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(codigo(e)).contains("CU24-07"));
        assertThatThrownBy(() -> consumir(UUID.randomUUID(), "nucleo_financiero.otra_cosa", ev))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(codigo(e)).contains("CU24-07"));
        var sinCampo = JSON.createObjectNode();
        assertThatThrownBy(() -> consumir(UUID.randomUUID(), PAGO, sinCampo))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(codigo(e)).contains("CU24-07"));
        UUID reversaId = UUID.randomUUID();
        var reversa = JSON.createObjectNode().put("transaccionOriginalId", tx.toString());
        assertThatThrownBy(() -> consumir(reversaId, AsentarEnElMayorLoDelSocio.REVERSA, reversa))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(codigo(e)).contains("CU24-06"));
        assertThat(contar("SELECT count(*) FROM nucleo_financiero.evento_consumido WHERE id_evento = ?", reversaId))
                .isZero();
        System.out.println(
                "INVALIDO | sin cuenta logica -> AP-CU24-02 | transaccion inexistente, tipo ajeno y carga sin"
                        + " transaccionId -> AP-CU24-07 | reversa antes del asiento -> AP-CU24-06 sin marcar (se reintenta)");
    }
}
