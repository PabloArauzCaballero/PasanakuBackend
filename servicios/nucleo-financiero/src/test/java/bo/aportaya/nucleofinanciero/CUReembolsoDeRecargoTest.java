package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.AporteCobrado;
import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeReembolsos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeReembolsos.Resultado;
import bo.aportaya.nucleofinanciero.aplicacion.ReembolsoEjecutado;
import bo.aportaya.nucleofinanciero.infraestructura.AporteAplicadoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-19 sobre un recargo por mora: la plata sale de la billetera del FONDO y garantia tiene que enterarse. */
class CUReembolsoDeRecargoTest extends BaseDeRecargo {

    private final ConsumoDeReembolsos reembolsos = new ConsumoDeReembolsos(
            new Datos(dsl),
            new CuentaBilleteraRepositorio(),
            libroReal,
            new AporteAplicadoRepositorio(),
            new CU24RegistrarAsiento(
                    new CuentaContableRepositorio(),
                    new AsientoRepositorio(),
                    new Outbox("nucleo_financiero"),
                    Reloj.delSistema()),
            new AsientoRepositorio(),
            new CuentaContableRepositorio(),
            (l, m) -> java.util.Optional.ofNullable(MAPEO.get(l + "." + m.name())),
            new Outbox("nucleo_financiero"),
            Reloj.delSistema());

    private static ReembolsoEjecutado reembolso(AporteCobrado cobro, String monto) {
        return new ReembolsoEjecutado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                cobro.pagoId(),
                cobro.obligacionId(),
                cobro.grupoId(),
                Dinero.de(monto, Moneda.BOB),
                cobro.canal());
    }

    private ConsumoDeReembolsos.Salida reembolsar(ReembolsoEjecutado r) {
        return transaccion.execute(t -> reembolsos.procesar(r));
    }

    private static List<JsonNode> avisos(UUID reembolsoId) {
        return dsl.fetch(
                        """
                        SELECT payload::text FROM nucleo_financiero.evento_dominio
                         WHERE tipo = 'nucleo_financiero.reembolso_aplicado' AND agregado_id = ?
                        """,
                        reembolsoId)
                .map(f -> {
                    try {
                        return new ObjectMapper().readTree(f.get(0, String.class));
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                });
    }

    @Test
    @DisplayName("pacto con garantia · productor: reembolsar parte de un recargo saca la plata del fondo y publica UN"
            + " reembolso_aplicado con todos los campos, aunque el evento llegue dos veces")
    void cumpleElPactoConGarantia() throws IOException {
        var a = aporte("100.00");
        UUID fondo = fondoDe(a.grupo());
        var cobro = recargo(a, "25.00");
        UUID original = procesar(cobro).transaccionId().orElseThrow();
        var r = reembolso(cobro, "10.00");

        var salida = reembolsar(r);
        assertThat(reembolsar(r).resultado()).isEqualTo(Resultado.DUPLICADO);

        assertThat(saldoDelLibro(fondo)).isEqualByComparingTo("15.00");
        var avisos = avisos(r.reembolsoId());
        assertThat(avisos).hasSize(1);
        JsonNode aviso = avisos.get(0);
        pacto().path("campos").fieldNames().forEachRemaining(campo -> assertThat(aviso.hasNonNull(campo))
                .as(campo)
                .isTrue());
        assertThat(aviso.path("transaccionOriginalId").asText()).isEqualTo(original.toString());
        assertThat(aviso.path("transaccionDevolucionId").asText())
                .isEqualTo(salida.transaccionId().orElseThrow().toString());
        assertThat(aviso.path("montoOriginal").asText()).isEqualTo("25.00");
        assertThat(aviso.path("monto").asText()).isEqualTo("10.00");
        assertThat(aviso.path("destino").asText()).isEqualTo("FONDO_GARANTIA");
    }

    @Test
    @DisplayName("limite: el reembolso de una cuota comun avisa destino GRUPO; garantia no lo toma por suyo")
    void deUnaCuota() {
        var cobro = cobrado(aporte("100.00"), "50.00");
        procesar(cobro);
        var r = reembolso(cobro, "50.00");
        reembolsar(r);
        assertThat(avisos(r.reembolsoId()))
                .singleElement()
                .satisfies(a -> assertThat(a.path("destino").asText()).isEqualTo("GRUPO"));
    }

    /** El recargo de una cuota que el fondo no cubrio: es de quien espero y va a la billetera del GRUPO, no a la del fondo. */
    private AporteCobrado recargoDeQuienEspero(Aporte a, String monto) {
        var base = recargo(a, monto);
        return new AporteCobrado(
                base.eventoId(),
                base.correlationId(),
                base.pagoId(),
                base.obligacionId(),
                base.grupoId(),
                base.usuarioId(),
                base.monto(),
                base.canal(),
                base.tipo(),
                java.util.Optional.of(true),
                base.participanteId());
    }

    @Test
    @DisplayName(
            "limite: el recargo de quien espero salio de la billetera del grupo; reembolsado entero o en parte, avisa"
                    + " destino GRUPO y no FONDO_GARANTIA")
    void deQuienEspero() {
        for (String monto : List.of("10.00", "25.00")) {
            var a = aporte("100.00");
            var cobro = recargoDeQuienEspero(a, "25.00");
            procesar(cobro);
            var r = reembolso(cobro, monto);
            reembolsar(r);
            assertThat(saldoDelLibro(a.billeteraDelGrupo()))
                    .isEqualByComparingTo(new java.math.BigDecimal("25.00").subtract(new java.math.BigDecimal(monto)));
            assertThat(avisos(r.reembolsoId()))
                    .singleElement()
                    .satisfies(x -> assertThat(x.path("destino").asText()).isEqualTo("GRUPO"));
        }
    }

    @Test
    @DisplayName(
            "rechaza: AP-CU14-01, un recargo devuelto desde el fondo de garantia no se reversa y el fondo no cambia")
    void unRecargoDevueltoNoSeReversa() {
        var a = aporte("100.00");
        UUID fondo = fondoDe(a.grupo());
        var cobro = recargo(a, "25.00");
        procesar(cobro);
        UUID devolucion = reembolsar(reembolso(cobro, "10.00")).transaccionId().orElseThrow();

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> Reversos.pedirYAutorizar(
                        transaccion,
                        reversoCU,
                        new bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso(
                                "rev-" + devolucion,
                                devolucion,
                                "ERROR_OPERATIVO",
                                "Se reembolso por error un recargo que correspondia cobrar"),
                        contextoDe(a.usuario()),
                        fixtura.usuario()))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU14-01"));

        assertThat(saldoDelLibro(fondo)).isEqualByComparingTo("15.00");
    }

    private static JsonNode pacto() throws IOException {
        String archivo = "contratos/pactos/nucleo-financiero-garantia-reembolso-aplicado.json";
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(raiz.resolve(archivo))) {
            raiz = raiz.getParent();
        }
        return new ObjectMapper().readTree(Files.readString(raiz.resolve(archivo)));
    }
}
