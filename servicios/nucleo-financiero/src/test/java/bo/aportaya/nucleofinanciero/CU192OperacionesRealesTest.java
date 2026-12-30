package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.dominio.ClaseDeOperacion;
import bo.aportaya.nucleofinanciero.dominio.MovimientoDelLibro;
import bo.aportaya.nucleofinanciero.dominio.SituacionContable;
import bo.aportaya.nucleofinanciero.infraestructura.ControlContableRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El control contra los asientos que escriben los consumos de verdad, no contra asientos armados para la prueba. */
class CU192OperacionesRealesTest extends BaseDeEntregas {

    private final ControlContableRepositorio control = new ControlContableRepositorio();

    private static UUID transaccion(String clave) {
        return (UUID) dslFixtura.fetchValue(
                "SELECT id FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia = ?", clave);
    }

    /** El movimiento que dejo ese hecho en la billetera: su clave sale del asiento, no de la entrega. */
    private static UUID movida(EventoRecibido evento) {
        return entregar(evento).transaccionId().orElseThrow();
    }

    private List<MovimientoDelLibro> de(ClaseDeOperacion clase, UUID id) {
        return control.deOperaciones(dslFixtura, clase, List.of(id)).getOrDefault(id, List.of());
    }

    private static ContextoSesion operador() {
        return ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private void reversar(UUID original) {
        var pide = operador();
        var pedida = conRolReal(() -> reversoCU.solicitar(
                new EntradaReverso(
                        UUID.randomUUID().toString(),
                        original,
                        "ERROR_OPERATIVO",
                        "se hizo por error y se devuelve completo"),
                reversoCU.porComprobar(original, operador()),
                operador()));
        conRolReal(() ->
                reversoCU.autorizar(pedida.solicitudId(), reversoCU.porComprobar(original, operador()), operador()));
    }

    @Test
    @DisplayName(
            "Dada una operación real de cada tipo y su reverso · Cuando se controla · Entonces ninguna figura como asiento que no coincide")
    void sanas() {
        var a = conPozo("300.00");
        alFondo(a, "80.00");
        UUID coberturaId = UUID.randomUUID();
        UUID deLaCobertura = movida(cobertura(coberturaId, a.grupo(), "50.00"));
        var cuota = cobrado(a, "100.00");
        procesar(cuota);
        var reembolso = reembolso(cuota, "40.00");
        conRolReal(() -> reembolsos.procesar(reembolso));
        var otra = cobrado(a, "20.00");
        procesar(otra);
        UUID entregaId = UUID.randomUUID();
        UUID deLaEntrega = movida(entrega(entregaId, a.grupo(), "150.00", "10.00"));

        Map<String, UUID> reales = new LinkedHashMap<>();
        reales.put("cuota", transaccion("aporte-cobrado:" + otra.pagoId()));
        reales.put("reembolso", transaccion("reembolso-ejecutado:" + reembolso.reembolsoId()));
        reales.put("cobertura", deLaCobertura);
        reales.put("entrega", deLaEntrega);
        reversar(reales.get("cuota"));
        reversar(reales.get("cobertura"));
        reales.values().forEach(id -> Asentado.exigir(dslFixtura, id));

        reales.forEach((nombre, id) -> {
            var movimientos = de(ClaseDeOperacion.MOVIMIENTO, id);
            assertThat(movimientos)
                    .as(nombre)
                    .hasSize(List.of("cuota", "cobertura").contains(nombre) ? 2 : 1)
                    .allSatisfy(m -> assertThat(m.situacion())
                            .as(nombre + " " + m.tipo())
                            .isEqualTo(SituacionContable.ASENTADA));
        });
        // El reembolso se abre con su propio identificador, y no con el de la cuota que devolvio.
        assertThat(de(ClaseDeOperacion.REEMBOLSO, reembolso.reembolsoId()))
                .singleElement()
                .satisfies(m -> {
                    assertThat(m.transaccionId()).isEqualTo(reales.get("reembolso"));
                    assertThat(m.situacion()).isEqualTo(SituacionContable.ASENTADA);
                });
        assertThat(de(ClaseDeOperacion.ENTREGA, entregaId)).singleElement().satisfies(m -> assertThat(m.situacion())
                .isEqualTo(SituacionContable.ASENTADA));
    }

    @Test
    @DisplayName("rechaza dar por buena una cobertura o una entrega cuyo asiento es por otro importe que la billetera")
    void otroImporte() {
        var a = conPozo("300.00");
        alFondo(a, "80.00");
        UUID coberturaId = UUID.randomUUID();
        UUID entregaId = UUID.randomUUID();
        UUID deLaCobertura = movida(cobertura(coberturaId, a.grupo(), "50.00"));
        UUID deLaEntrega = movida(entrega(entregaId, a.grupo(), "150.00", "0.00"));

        // Como quedaria si la billetera moviera otro importe: con las reglas apagadas y sin confirmar.
        var situaciones = new java.util.ArrayList<SituacionContable>();
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> dslFixtura.transaction(x -> {
                    var t = org.jooq.impl.DSL.using(x);
                    t.execute("SET LOCAL session_replication_role = replica");
                    t.execute(
                            "UPDATE nucleo_financiero.transaccion_billetera SET monto_total = monto_total * 2 WHERE id IN (?, ?)",
                            deLaCobertura,
                            deLaEntrega);
                    situaciones.add(control.deOperaciones(t, ClaseDeOperacion.MOVIMIENTO, List.of(deLaCobertura))
                            .get(deLaCobertura)
                            .get(0)
                            .situacion());
                    situaciones.add(control.deOperaciones(t, ClaseDeOperacion.ENTREGA, List.of(entregaId))
                            .get(entregaId)
                            .get(0)
                            .situacion());
                    throw new IllegalStateException("se deshace");
                })))
                .hasMessage("se deshace");
        assertThat(situaciones).containsOnly(SituacionContable.ASIENTO_NO_COINCIDE);
    }
}
