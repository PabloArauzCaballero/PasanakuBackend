package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.ReembolsosPendientes;
import bo.aportaya.aportes.aplicacion.ReembolsosPendientes.Fila;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.ReembolsosPendientesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-19 · la lectura de reembolsos pendientes, con {@code svc_aportes} y el rol de quien autoriza. */
class CU19PendientesTest extends BaseDeAportes {

    private final ReembolsosPendientes pendientes = new ReembolsosPendientes(
            new Datos(dsl), new ReembolsosPendientesRepositorio(), new PagoRepositorio(), CANALES);

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private static ContextoSesion responsable(UUID quien) {
        return ContextoSesion.de(
                quien, "RESPONSABLE_RIESGOS", new Traza(UUID.randomUUID().toString()));
    }

    private <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return acto.get();
        });
    }

    private UUID pagoDe(UUID usuario) {
        var obligacion = fixtura.obligacion(usuario, "100.00", 10);
        return transaccion
                .execute(t -> cobroCU.acreditar(
                        new EntradaCobro(
                                "cob-" + UUID.randomUUID(),
                                obligacion.id(),
                                bob("100.00"),
                                bob("0.00"),
                                "BILLETERA_MOVIL",
                                "ref-" + UUID.randomUUID(),
                                Optional.empty(),
                                true),
                        contextoDe(usuario)))
                .pagoId();
    }

    private UUID pide(UUID quien, UUID pago, String monto) {
        return transaccion
                .execute(t -> reembolsoCU.solicitar(
                        new EntradaReembolso(
                                pago, bob(monto), "DUPLICADO", UUID.randomUUID().toString()),
                        contextoDe(quien)))
                .reembolsoId();
    }

    private List<Fila> todos(UUID quien) {
        var filas = new ArrayList<Fila>();
        OffsetDateTime desde = null;
        UUID desdeId = null;
        while (true) {
            var d = desde;
            var i = desdeId;
            var p = comoServicio(() -> pendientes.listar(d, i, 2, responsable(quien)));
            filas.addAll(p.items());
            if (!p.hayMas()) {
                return filas;
            }
            desde = p.items().getLast().pendiente().solicitadoEn();
            desdeId = p.items().getLast().pendiente().reembolsoId();
        }
    }

    private Optional<Fila> uno(UUID quien, UUID reembolso) {
        return todos(quien).stream()
                .filter(f -> f.pendiente().reembolsoId().equals(reembolso))
                .findFirst();
    }

    @Test
    @DisplayName("rls: dice el importe del pago, los otros reembolsos y lo que queda; aprobado, ya no esta pendiente")
    void loQueSeVe() {
        UUID duena = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID pago = pagoDe(duena);
        UUID primero = pide(duena, pago, "40.00");
        UUID segundo = pide(duena, pago, "35.00");

        assertThat(uno(duena, primero).orElseThrow().loPidio()).isTrue();
        Fila fila = uno(otra, primero).orElseThrow();
        assertThat(fila.loPidio()).isFalse();
        assertThat(fila.pendiente().monto() + " " + fila.pendiente().montoDelPago() + " " + fila.otros() + " "
                        + fila.queda())
                .isEqualTo("40.00 100.00 35.00 25.00");

        transaccion.execute(t -> aprobacionCU.aprobar(primero, responsable(otra)));

        assertThat(uno(otra, primero)).isEmpty();
        Fila resto = uno(otra, segundo).orElseThrow();
        assertThat(resto.otros() + " " + resto.queda()).isEqualTo("40.00 25.00");
    }

    @Test
    @DisplayName("rls · las paginas de a dos traen todo en orden y sin repetir")
    void paginas() {
        UUID duena = fixtura.usuario();
        UUID pago = pagoDe(duena);
        var mios = new ArrayList<UUID>();
        for (int i = 0; i < 5; i++) {
            mios.add(pide(duena, pago, "1.00"));
        }
        assertThat(todos(fixtura.usuario()).stream()
                        .map(f -> f.pendiente().reembolsoId())
                        .toList())
                .doesNotHaveDuplicates()
                .containsSubsequence(mios);
    }
}
