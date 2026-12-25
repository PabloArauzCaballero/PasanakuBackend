package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU21EmitirOrdenDeCobro;
import bo.aportaya.aportes.aplicacion.ComisionDePasanaku;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-21 · tarifas guardo la cotizacion y la orden no llego a emitirse. DOBLE de tarifas (regla 65) con lo que importa de la
 * real: la misma clave devuelve la MISMA cotizacion, tambien vencida, y cada una vale 15 minutos.
 */
class CU21CotizacionVencidaTest extends BaseDeComisionEnLaOrden {

    @Test
    @DisplayName(
            "reintento · una cotizacion que vencio sin que saliera la orden no traba esa clave: pasado el rato se pide otra")
    void noQuedaTrabada() {
        var ahora = new AtomicReference<>(Instant.parse("2026-12-10T12:09:50Z"));
        Map<String, ComisionDePasanaku.Cotizacion> guardadas = new HashMap<>();
        Reloj reloj = ahora::get;
        ComisionDePasanaku tarifas = pedido -> Optional.of(guardadas.computeIfAbsent(pedido.clave(), k -> {
            var comision = Dinero.de("12.50", Moneda.BOB);
            return new ComisionDePasanaku.Cotizacion(
                    UUID.randomUUID(),
                    comision,
                    Dinero.cero(Moneda.BOB),
                    comision,
                    ahora.get().plus(Duration.ofMinutes(15)).atOffset(ZoneOffset.UTC));
        }));
        var falla = new java.util.concurrent.atomic.AtomicBoolean(true);
        var queFalla = new OrdenCobroRepositorio() {
            @Override
            public void bloquearClave(org.jooq.DSLContext d, UUID obligacionId, String clave) {
                if (falla.get()) {
                    throw new IllegalStateException("la base se corto antes de guardar la orden (doble)");
                }
                super.bloquearClave(d, obligacionId, clave);
            }
        };
        var cu = new CU21EmitirOrdenDeCobro(
                new Datos(dsl), gestor, queFalla, reloj, new ObligacionRepositorio(), tarifas);
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        var pedido = entrada(ob.id(), prov, pagador, "500.00", "ref-v-1", "k-v-1");
        // Tarifas cotizo y despues algo fallo: la orden no se guardo.
        assertThatThrownBy(() -> cu.emitir(pedido, contextoDe(pagador))).hasMessageContaining("la base se corto");
        assertThat(guardadas).hasSize(1);

        // Enseguida, la misma cotizacion; pasados 20 minutos, vencida, se pide otra y la orden sale.
        ahora.set(ahora.get().plusSeconds(5));
        assertThatThrownBy(() -> cu.emitir(pedido, contextoDe(pagador))).hasMessageContaining("la base se corto");
        assertThat(guardadas).hasSize(1);
        falla.set(false);
        ahora.set(ahora.get().plus(Duration.ofMinutes(20)));
        var orden = cu.emitir(pedido, contextoDe(pagador));

        assertThat(orden.montoComision()).isEqualByComparingTo("12.50");
        assertThat(guardadas).hasSize(2);
        assertThat(contar("SELECT count(*)::int FROM aportes.orden_cobro WHERE obligacion_id = ?", ob.id()))
                .isEqualTo(1);
    }
}
