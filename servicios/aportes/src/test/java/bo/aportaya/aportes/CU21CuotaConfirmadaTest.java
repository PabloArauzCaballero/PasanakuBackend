package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.IdentidadDeEnsayo.Evidencia;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.ConfirmacionDePago;
import bo.aportaya.aportes.aplicacion.PagarCuotaConfirmada;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-21 · pagar la cuota con saldo pide siempre el segundo factor. */
class CU21CuotaConfirmadaTest extends BaseDeCuotaConfirmada {

    @Test
    @DisplayName(
            "Dada una cuota de Bs 100 · Cuando la persona confirma el pago con su segundo factor · Entonces se cobra una vez · Y repetir la misma clave, sin confirmacion o con una nueva, devuelve el mismo pago")
    void confirmadaSeCobraUnaVez() {
        UUID clave = UUID.randomUUID();

        var pagada = pagar(clave, confirmada(clave));

        assertThat(pagada.estado()).as(pagada.json().toString()).isEqualTo(201);
        assertThat(pagada.json().path("estadoPago").asText()).isEqualTo("EN_PROCESO");
        for (String otra : new String[] {null, confirmada(clave), "cualquier-cosa"}) {
            var repetida = pagar(clave, otra);
            assertThat(repetida.estado()).as(repetida.json().toString()).isEqualTo(200);
            assertThat(repetida.json().path("pagoId")).isEqualTo(pagada.json().path("pagoId"));
        }
        assertThat(pagos()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · sin confirmar AP-CU21-13; vencida, ajena o de otra cosa AP-CU21-14: no se cobra nada")
    void sinConfirmar() {
        UUID clave = UUID.randomUUID();
        String buena = huella(billetera, obligacion, "100.00", clave);
        assertThat(pagar(clave, null).codigo()).isEqualTo("AP-CU21-13");
        var malas = new LinkedHashMap<String, Evidencia>();
        malas.put("vencida", new Evidencia(persona, "PAGO_CUOTA", "aportaya-aportes", "mfa", buena, -1));
        malas.put(
                "de otra persona",
                new Evidencia(UUID.randomUUID(), "PAGO_CUOTA", "aportaya-aportes", "mfa", buena, 300));
        malas.put("de otro acto", new Evidencia(persona, "COMPRA", "aportaya-aportes", "mfa", buena, 300));
        malas.put(
                "para otro servicio",
                new Evidencia(persona, "PAGO_CUOTA", "aportaya-nucleo-financiero", "mfa", buena, 300));
        malas.put("sin segundo factor", new Evidencia(persona, "PAGO_CUOTA", "aportaya-aportes", "pwd", buena, 300));
        malas.put("sin ligar", Evidencia.de(persona, null));
        malas.put("otro importe", Evidencia.de(persona, huella(billetera, obligacion, "1.00", clave)));
        malas.put("otra cuota", Evidencia.de(persona, huella(billetera, UUID.randomUUID(), "100.00", clave)));
        malas.put("otra billetera", Evidencia.de(persona, huella(UUID.randomUUID(), obligacion, "100.00", clave)));
        malas.put("otra clave", Evidencia.de(persona, huella(billetera, obligacion, "100.00", UUID.randomUUID())));

        malas.forEach(
                (cual, mala) -> assertThat(pagar(clave, identidad.firmar(mala)).codigo())
                        .as(cual)
                        .isEqualTo("AP-CU21-14"));
        assertThat(pagar(clave, "inventada").codigo()).isEqualTo("AP-CU21-14");
        assertThat(enviar(clave, "{}").codigo()).as("la app anterior").isEqualTo("AP-CU21-13");
        assertThat(enviar(clave, "{\"cuentaBilleteraId\":\"" + billetera + "\"}")
                        .codigo())
                .as("a medias")
                .isEqualTo("AP-CU21-14");
        assertThat(pagos()).isZero();
    }

    @Test
    @DisplayName("rechaza · si lo que se debe cambio despues de confirmar, no se cobra otro importe (AP-CU21-14)")
    void cambioElPendiente() {
        UUID clave = UUID.randomUUID();
        String porCien = confirmada(clave);
        transaccion.execute(t -> cobroCU.acreditar(
                new EntradaCobro(
                        "parcial-" + clave,
                        obligacion,
                        Dinero.de("30.00", Moneda.BOB),
                        Dinero.cero(Moneda.BOB),
                        "BILLETERA_MOVIL",
                        "ref-" + clave,
                        Optional.empty(),
                        true),
                contextoDe(persona)));

        assertThat(pagar(clave, porCien).codigo()).isEqualTo("AP-CU21-14");
        assertThat(pagos()).isEqualTo(1);

        var porSetenta =
                pagar(clave, identidad.firmar(Evidencia.de(persona, huella(billetera, obligacion, "70.00", clave))));
        assertThat(porSetenta.estado()).as(porSetenta.json().toString()).isEqualTo(201);
    }

    @Test
    @DisplayName("concurrencia · seis envios de la misma cuota confirmada: un solo pago, y los seis lo ven")
    void seisALaVez() throws Exception {
        UUID clave = UUID.randomUUID();
        String evidencia = confirmada(clave);
        var tareas = new ArrayList<Callable<Http>>();
        for (int i = 0; i < 6; i++) {
            tareas.add(() -> pagar(clave, evidencia));
        }
        var vistos = new ArrayList<String>();
        try (var hilos = Executors.newFixedThreadPool(6)) {
            for (var f : hilos.invokeAll(tareas)) {
                assertThat(f.get().estado()).as(f.get().json().toString()).isIn(200, 201);
                vistos.add(f.get().json().path("pagoId").asText());
            }
        }
        assertThat(vistos).hasSize(6).containsOnly(vistos.get(0));
        assertThat(pagos()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · con el interruptor apagado se admite que falte, nunca una confirmacion que no vale")
    void enConvivencia() {
        var apagado = new PagarCuotaConfirmada(
                datos,
                transacciones,
                new ObligacionRepositorio(),
                new PagoRepositorio(),
                cobro,
                new ConfirmacionDePago(
                        (usuario, evidencia, pago) -> Optional.empty(), false, new SimpleMeterRegistry()),
                saldos);
        var ctx = contextoDe(persona);
        var mala = Optional.of(new ConfirmacionDePago.Presentada(billetera, "inventada"));

        assertThat(org.assertj.core.api.Assertions.catchThrowable(
                        () -> apagado.pagar("sin-1", obligacion, mala, true, Optional.empty(), Optional.empty(), ctx)))
                .hasMessageContaining("no vale para esto");
        assertThat(apagado.pagar("sin-1", obligacion, Optional.empty(), true, Optional.empty(), Optional.empty(), ctx)
                        .estadoPago())
                .isEqualTo("EN_PROCESO");
        assertThat(pagos()).isEqualTo(1);
    }
}
