package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision;
import bo.aportaya.tarifas.aplicacion.DevolucionesPendientes;
import bo.aportaya.tarifas.aplicacion.DevolucionesPendientes.Fila;
import bo.aportaya.tarifas.aplicacion.DevolucionesPendientes.Impedimento;
import bo.aportaya.tarifas.infraestructura.DevengoRepositorio;
import bo.aportaya.tarifas.infraestructura.DevolucionRepositorio;
import bo.aportaya.tarifas.infraestructura.DevolucionesPendientesRepositorio;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-33 · la lectura de devoluciones pendientes, con {@code svc_tarifas} y el rol de quien autoriza. */
class CU33PendientesTest extends BaseDeTarifas {

    private final DevolucionesPendientes pendientes = new DevolucionesPendientes(
            new Datos(dsl),
            new DevolucionesPendientesRepositorio(),
            new DevengoRepositorio(),
            new DevolucionRepositorio());

    private UUID pago;

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private UUID devengoFacturado() {
        String corto = UUID.randomUUID().toString().substring(0, 8);
        UUID tarifario = fixtura.tarifarioVigente("TAR-" + corto);
        UUID concepto = fixtura.conceptoPorcentual(
                tarifario,
                fixtura.hechoGenerador("ENTREGA-" + corto),
                fixtura.politicaDeRedondeo("CENT-" + corto, "0.01", "BANCARIO"),
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0030",
                null,
                null,
                false,
                false);
        fixtura.activar(tarifario);
        pago = fixtura.usuario();
        UUID devengo = facturacion.devengoCobrado(concepto, tarifario, pago, "18.00", "2026-08");
        facturacion.factura(devengo, pago, facturacion.datosDeFacturacion(pago), "18.00", "VALIDADA", null);
        return devengo;
    }

    private static ContextoSesion responsable(UUID quien) {
        return ContextoSesion.de(
                quien, "RESPONSABLE_RIESGOS", new Traza(UUID.randomUUID().toString()));
    }

    private <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_tarifas");
            return acto.get();
        });
    }

    private UUID pide(UUID quien, UUID devengo, String monto) {
        return comoServicio(() -> devolucionCU.solicitar(
                        new CU33DevolverComision.EntradaSolicitud(
                                devengo,
                                "RECLAMO_PROCEDENTE",
                                "Reclamo procedente",
                                Dinero.de(monto, Moneda.BOB),
                                "ABONO_BILLETERA",
                                Optional.empty(),
                                UUID.randomUUID().toString()),
                        responsable(quien)))
                .devolucionId();
    }

    @Test
    @DisplayName(
            "Dada una devolución pedida por un reclamo y otra sin reclamo · Cuando otra persona mira lo pendiente · Entonces solo la primera dice de qué reclamo nació")
    void deQueReclamo() {
        UUID devengo = devengoFacturado();
        UUID pide = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID reclamo = facturacion.reclamo(pago);
        UUID sinReclamo = pide(pide, devengo, "1.00");
        UUID conReclamo = comoServicio(() -> devolucionCU.solicitar(
                        new CU33DevolverComision.EntradaSolicitud(
                                devengo,
                                "RECLAMO_PROCEDENTE",
                                "Reclamo procedente",
                                Dinero.de("2.00", Moneda.BOB),
                                "ABONO_BILLETERA",
                                Optional.of(reclamo),
                                UUID.randomUUID().toString()),
                        responsable(pide)))
                .devolucionId();

        assertThat(una(otra, conReclamo).pendiente().reclamoId()).isEqualTo(reclamo);
        assertThat(una(otra, sinReclamo).pendiente().reclamoId()).isNull();
    }

    private List<Fila> todas(UUID quien) {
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
            desde = p.items().getLast().pendiente().solicitadaEn();
            desdeId = p.items().getLast().pendiente().devolucionId();
        }
    }

    private Fila una(UUID quien, UUID devolucion) {
        return todas(quien).stream()
                .filter(f -> f.pendiente().devolucionId().equals(devolucion))
                .findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName(
            "rls: dice cuanto se cobro, cuanto se devolvio y lo que queda; y por que quien mira no puede autorizar")
    void loQueSeVe() {
        UUID devengo = devengoFacturado();
        UUID pide = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID primera = pide(pide, devengo, "10.00");
        UUID segunda = pide(pide, devengo, "10.00");

        assertThat(una(pide, primera).impedimento()).contains(Impedimento.LA_PEDISTE);
        assertThat(una(pago, primera).impedimento()).contains(Impedimento.TENES_PARTE);
        Fila antes = una(otra, primera);
        assertThat(antes.impedimento()).isEmpty();
        assertThat(antes.cobrado() + " " + antes.yaDevuelto() + " " + antes.queda())
                .isEqualTo("18.00 0.00 18.00");

        comoServicio(() -> devolucionCU.autorizar(primera, responsable(otra)));

        // Ya no esta la primera, y la segunda no entra en lo que queda: se dice antes de intentarlo.
        assertThat(todas(otra)).noneMatch(f -> f.pendiente().devolucionId().equals(primera));
        Fila despues = una(otra, segunda);
        assertThat(despues.yaDevuelto() + " " + despues.queda()).isEqualTo("10.00 8.00");
        assertThat(despues.impedimento()).contains(Impedimento.NO_QUEDA);
    }

    @Test
    @DisplayName("rls · las paginas de a dos traen todo en orden y sin repetir")
    void paginas() {
        UUID devengo = devengoFacturado();
        UUID pide = fixtura.usuario();
        var mias = new ArrayList<UUID>();
        for (int i = 0; i < 5; i++) {
            mias.add(pide(pide, devengo, "1.00"));
        }
        assertThat(todas(fixtura.usuario()).stream()
                        .map(f -> f.pendiente().devolucionId())
                        .toList())
                .doesNotHaveDuplicates()
                .containsSubsequence(mias);
    }
}
