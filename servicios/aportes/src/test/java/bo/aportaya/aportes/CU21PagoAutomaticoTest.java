package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.FixturaDeAportes.Obligacion;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU21CompensarAporte;
import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import bo.aportaya.aportes.aplicacion.DevolucionDeUnPago;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.MoraDeCuotasVencidas;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoAlVencer;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoAlVencer.Resultado;
import bo.aportaya.aportes.dominio.PasarelaDePagos;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El pago automatico cobra una vez, a nombre de la persona, y solo figura pagado con el debito hecho. */
class CU21PagoAutomaticoTest extends BaseDePagoAutomatico {

    @Test
    @DisplayName(
            "cuadre · vence hoy: pide el débito de la cuota completa a nombre de la persona, y queda pagada recién con el débito")
    void pideANombreDeLaPersona() {
        UUID persona = fixtura.usuario();
        var o = encendida(persona, 0);

        assertThat(correr().pedidas()).isEqualTo(1);

        var pedido = pedidoDeDebito(o.id());
        assertThat(pedido.get("persona")).as("no el proceso").isEqualTo(persona.toString());
        assertThat(pedido.get("monto")).isEqualTo("100.00");
        assertThat(pedido.get("canal")).isEqualTo("BILLETERA_MOVIL");
        assertThat(pedido.get("grupo")).isEqualTo("Grupo");
        assertThat(cuota(o.id())).isEqualTo("PENDIENTE");

        debito(o.id(), UUID.fromString(pedido.get("pago", String.class)), true);
        assertThat(cuota(o.id())).isEqualTo("PAGADO");
        assertThat(correr().pedidas()).as("ya pagada").isZero();
        assertThat(pagos(o.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("reintento · no alcanza: no se cobra nada y se avisa; el mismo día no insiste, al día siguiente sí")
    void noAlcanza() {
        var o = encendida(fixtura.usuario(), 0);
        correr();
        debito(o.id(), elPago(o.id()), false);

        assertThat(cuota(o.id())).isEqualTo("PENDIENTE");
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_compensado' AND agregado_id = ?",
                        o.id()))
                .isEqualTo(1);
        correr();
        assertThat(pagos(o.id())).as("un intento por dia").isEqualTo(1);

        reloj = Reloj.fijo(Instant.now().plus(Duration.ofDays(1)));
        assertThat(correr().pedidas()).isEqualTo(1);
        assertThat(pagos(o.id())).isEqualTo(2);
        debito(o.id(), elPago(o.id()), true);
        assertThat(cuota(o.id())).isEqualTo("PAGADO");
    }

    @Test
    @DisplayName("reintento · mientras espera el débito, otra corrida no pide otro")
    void enProceso() {
        var o = encendida(fixtura.usuario(), 0);
        correr();
        assertThat(correr().pedidas()).isZero();
        assertThat(pagos(o.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia · dos réplicas a la vez: un solo pago y un solo pedido de débito")
    void dosReplicas() throws Exception {
        var o = encendida(fixtura.usuario(), 0);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var una = pool.submit(this::correr);
            var otra = pool.submit(this::correr);
            una.get();
            otra.get();
        }
        assertThat(pagos(o.id())).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?",
                        o.id()))
                .isEqualTo(1);
    }
}
