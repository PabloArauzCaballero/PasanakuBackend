package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision;
import bo.aportaya.tarifas.aplicacion.CU33RechazarDevolucion;
import bo.aportaya.tarifas.infraestructura.DevengoRepositorio;
import bo.aportaya.tarifas.infraestructura.DevolucionRepositorio;
import bo.aportaya.tarifas.infraestructura.RechazoDeDevolucionRepositorio;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** CU-33 · rechazar o retirar una devolucion pedida (condicion 160, R-TAR-25), con {@code svc_tarifas}. */
class CU33RechazoTest extends BaseDeTarifas {

    private static final String MOTIVO = "La comision estaba bien cobrada: no corresponde devolverla.";

    private final CU33RechazarDevolucion rechazo = new CU33RechazarDevolucion(
            new Datos(dsl),
            new DevengoRepositorio(),
            new DevolucionRepositorio(),
            new RechazoDeDevolucionRepositorio(),
            new Outbox("tarifas"),
            Reloj.delSistema());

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
        return pide(quien, devengo, monto, Optional.empty());
    }

    private UUID pide(UUID quien, UUID devengo, String monto, Optional<UUID> reclamo) {
        return comoServicio(() -> devolucionCU.solicitar(
                        new CU33DevolverComision.EntradaSolicitud(
                                devengo,
                                "RECLAMO_PROCEDENTE",
                                "Reclamo procedente",
                                Dinero.de(monto, Moneda.BOB),
                                "ABONO_BILLETERA",
                                reclamo,
                                UUID.randomUUID().toString()),
                        responsable(quien)))
                .devolucionId();
    }

    private void rechaza(UUID quien, UUID devolucion) {
        comoServicio(() -> {
            rechazo.rechazar(devolucion, MOTIVO, responsable(quien));
            return null;
        });
    }

    private void falla(String codigo, org.assertj.core.api.ThrowableAssert.ThrowingCallable acto) {
        assertThatThrownBy(acto).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }

    private int en(UUID devolucion, String estado) {
        return contar(
                "SELECT count(*)::int FROM tarifas.devolucion_comision WHERE id = ? AND estado = ?",
                devolucion,
                estado);
    }

    @Test
    @DisplayName("Dado una devolución SOLICITADA · Cuando otra persona del cargo la rechaza con su motivo"
            + " · Entonces queda RECHAZADA sin nota de crédito ni evento y no cambia más")
    void laRechazaOtra() {
        UUID devengo = devengoFacturado();
        UUID pide = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID devolucion = pide(pide, devengo, "18.00");

        falla("AP-CU33-06", () -> rechaza(pago, devolucion));
        falla(
                "AP-CU33-07",
                () -> comoServicio(() -> {
                    rechazo.rechazar(devolucion, "   no va                ", responsable(otra));
                    return null;
                }));
        rechaza(otra, devolucion);
        rechaza(otra, devolucion); // el mismo pedido otra vez

        assertThat(contar(
                        """
                        SELECT count(*)::int FROM tarifas.devolucion_comision
                         WHERE id = ? AND estado = 'RECHAZADA' AND rechazada_por = ? AND motivo_rechazo = ?
                           AND rechazada_en IS NOT NULL AND autorizada_por IS NULL AND ejecutada_en IS NULL""",
                        devolucion,
                        otra,
                        MOTIVO))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.nota_credito_debito WHERE devolucion_comision_id = ?",
                        devolucion))
                .isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.evento_dominio WHERE tipo = 'tarifas.comision_devuelta' AND agregado_id = ?",
                        devolucion))
                .isZero();
        falla("AP-CU33-05", () -> comoServicio(() -> devolucionCU.autorizar(devolucion, responsable(otra))));
        falla("AP-CU33-05", () -> rechaza(fixtura.usuario(), devolucion));
        // R-TAR-25: ni por fuera del servicio vuelve a estar pendiente.
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE tarifas.devolucion_comision SET estado = 'SOLICITADA', rechazada_por = NULL WHERE id = ?",
                        devolucion))
                .hasStackTraceContaining("R-TAR-25");
        UUID nueva = pide(pide, devengo, "18.00");
        comoServicio(() -> devolucionCU.autorizar(nueva, responsable(otra)));
        assertThat(en(nueva, "EJECUTADA")).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · quien la pidio la retira; lo ya ejecutado no se rechaza")
    void laRetira() {
        UUID devengo = devengoFacturado();
        UUID pide = fixtura.usuario();
        UUID retirada = pide(pide, devengo, "5.00");
        rechaza(pide, retirada);
        assertThat(en(retirada, "RECHAZADA")).isEqualTo(1);

        UUID hecha = pide(pide, devengo, "5.00");
        UUID otra = fixtura.usuario();
        comoServicio(() -> devolucionCU.autorizar(hecha, responsable(otra)));
        falla("AP-CU33-05", () -> rechaza(otra, hecha));
        assertThat(en(hecha, "EJECUTADA")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · la de un reclamo avisa una vez, con la forma del pacto con cumplimiento; sin reclamo no avisa")
    void avisaAlReclamo() throws Exception {
        UUID devengo = devengoFacturado();
        UUID pide = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID reclamo = facturacion.reclamo(pago);
        UUID sinReclamo = pide(pide, devengo, "2.00");
        UUID conReclamo = pide(pide, devengo, "3.00", Optional.of(reclamo));
        UUID retirada = pide(pide, devengo, "4.00", Optional.of(reclamo));
        rechaza(otra, sinReclamo);
        rechaza(otra, conReclamo);
        rechaza(otra, conReclamo);
        rechaza(pide, retirada);

        assertThat(avisos(sinReclamo)).isEmpty();
        assertThat(avisos(conReclamo)).hasSize(1);
        var json = new ObjectMapper();
        var aviso = json.readTree(avisos(conReclamo).getFirst());
        var pacto = json.readTree(
                Files.readString(raiz().resolve("contratos/pactos/tarifas-cumplimiento-devolucion-rechazada.json")));
        assertThat(aviso.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(() -> pacto.path("campos")
                .fieldNames());
        assertThat(aviso.path("reclamoId").asText()).isEqualTo(reclamo.toString());
        assertThat(aviso.path("rechazadaPor").asText()).isEqualTo(otra.toString());
        assertThat(aviso.path("retirada").asText()).isEqualTo("false");
        assertThat(aviso.toString()).doesNotContain(MOTIVO);
        assertThat(json.readTree(avisos(retirada).getFirst()).path("retirada").asText())
                .isEqualTo("true");
    }

    private List<String> avisos(UUID devolucion) {
        return dslFixtura
                .fetch(
                        "SELECT payload::text FROM tarifas.evento_dominio WHERE tipo = 'tarifas.devolucion_rechazada' AND agregado_id = ?",
                        devolucion)
                .getValues(0, String.class);
    }

    private static Path raiz() {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(p.resolve("contratos/pactos"))) {
            p = p.getParent();
        }
        return p;
    }

    @RepeatedTest(10)
    @DisplayName("concurrencia · rechazar y autorizar a la vez: gana uno solo y el otro se entera")
    void aLaVez() throws Exception {
        UUID devolucion = pide(fixtura.usuario(), devengoFacturado(), "18.00");
        UUID una = fixtura.usuario();
        UUID otra = fixtura.usuario();
        List<Callable<Boolean>> dos = List.of(
                () -> gana(() -> rechaza(una, devolucion)),
                () -> gana(() -> comoServicio(() -> devolucionCU.autorizar(devolucion, responsable(otra)))));
        int ganaron = 0;
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (var f : hilos.invokeAll(dos)) {
                ganaron += f.get() ? 1 : 0;
            }
        }
        assertThat(ganaron).isEqualTo(1);
        assertThat(en(devolucion, "RECHAZADA") + en(devolucion, "EJECUTADA")).isEqualTo(1);
    }

    private static boolean gana(Runnable acto) {
        try {
            acto.run();
            return true;
        } catch (ErrorDeNegocio perdio) {
            assertThat(perdio.codigo().valor()).isEqualTo("AP-CU33-05");
            return false;
        }
    }
}
