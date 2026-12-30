package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-192 · ningun tipo de movimiento de billetera entra sin que alguien diga cual es su asiento. Si falla, lo nuevo se asienta y
 * se prueba con {@link Asentado#exigir}, o queda apagado y anotado aca con su motivo.
 */
class TodoMovimientoConAsientoTest {

    private static final String FUENTES = "servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/";
    private static final String PRUEBAS = "servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/";

    /** Tipo -> la prueba que lo ejecuta y exige su asiento. */
    private static final Map<String, String> CON_ASIENTO = Map.ofEntries(
            Map.entry("RECARGA", "CU10AsientoEspejoTest"),
            Map.entry("RETIRO", "CU11RetiroDePuntaAPuntaTest"),
            Map.entry("TRANSFERENCIA_P2P", "CU12AsientoDeTransferenciaTest"),
            Map.entry("COMPRA_A_ALIADO", "CU12PagoANegocioPorQrTest"),
            Map.entry("APORTE_A_GRUPO", "CU192OperacionesRealesTest"),
            Map.entry("DEVOLUCION", "CU192OperacionesRealesTest"),
            Map.entry("COBERTURA_GARANTIA", "CU192OperacionesRealesTest"),
            Map.entry("ENTREGA_DE_FONDO", "CU192OperacionesRealesTest"),
            Map.entry("REVERSO", "CU12AsientoDeTransferenciaTest"),
            Map.entry("AJUSTE_OPERATIVO", "CU245EntregaDeLoRecuperadoTest"),
            Map.entry("REPOSICION_GARANTIA", "CU24RecuperacionEnBilleteraTest"));

    /**
     * Les falta la cuenta de la custodia de inversion, que define Contabilidad (ADR-094). La inversion se rechaza (AP-CU24-02); el
     * rescate se paga, por decision del usuario, y el control lo informa como sin asiento. Con la cuenta, nacen los dos con el suyo.
     */
    private static final Map<String, String> ESPERAN_LA_CUENTA =
            Map.of("INVERSION", "CU12RescateTest", "RESCATE_INVERSION", "CU12RescateTest");

    /** En el catalogo de la base, pero el servicio no escribe ninguno. */
    private static final Set<String> NADIE_LOS_ESCRIBE =
            Set.of("COBRO_COMISION", "COBRO_IMPUESTO", "COMPRA_EN_MERCADO", "RECARGO_MORA");

    /** Quien escribe en el libro -> como queda su asiento. */
    private static final Map<String, String> QUIEN_ESCRIBE = Map.ofEntries(
            Map.entry("AbonoDeRecarga", "nace con el"),
            Map.entry("AsentarConBilletera", "nace con el (entrega y cobertura)"),
            Map.entry("AsentarRecuperacionDelFondo", "uno solo, el que propone garantia por su evento"),
            Map.entry("ConsumoDeAportes", "nace con el"),
            Map.entry("ConsumoDeReembolsos", "nace con el"),
            Map.entry("DevolucionDeCuotaPorQr", "nace con el"),
            Map.entry("EntregaDeLoRecuperado", "nace con el"),
            Map.entry("CU12TransferirSaldo", "nace con el, y la base lo exige (R-CTB-19)"),
            Map.entry("PagarANegocioPorQr", "nace con el"),
            Map.entry("PagarReparto", "nace con el"),
            Map.entry(
                    "ResolucionDeRetiro",
                    "de una persona, nace con el; de un socio, por evento (AsentarEnElMayorLoDelSocio)"),
            Map.entry(
                    "CU13PagarAlAliado", "sin socio, nace con el; con socio, por evento (AsentarEnElMayorLoDelSocio)"),
            Map.entry("ConsumoDeDevolucionDelFondo", "uno solo por el total, que pide garantia por su evento"),
            Map.entry("CU14ReversarTransaccion", "nace con el contra-asiento del original, si el original tiene"),
            Map.entry("ReversarConBilletera", "nace con el contra-asiento de la entrega que el banco devolvio"),
            Map.entry("CU13EjecutarConDestino", "nace con el, o se rechaza"),
            Map.entry("CU12AcreditarRescate", "nace con el; sin la cuenta se paga igual y el control lo informa"));

    @Test
    @DisplayName("un tipo nuevo del catalogo no entra sin decir cual es su asiento o por que esta apagado")
    void tipos() throws IOException {
        var dichos = new TreeSet<>(CON_ASIENTO.keySet());
        dichos.addAll(ESPERAN_LA_CUENTA.keySet());
        dichos.addAll(NADIE_LOS_ESCRIBE);
        assertThat(dichos).hasSize(CON_ASIENTO.size() + ESPERAN_LA_CUENTA.size() + NADIE_LOS_ESCRIBE.size());
        assertThat(delCatalogo()).isNotEmpty().isEqualTo(dichos);
    }

    @Test
    @DisplayName("quien escribe en el libro esta en la lista, y nadie escribe un tipo que se dice sin uso")
    void escritores() throws IOException {
        var hallados = new TreeMap<String, String>();
        try (var archivos = Files.walk(raiz().resolve(FUENTES + "aplicacion"))) {
            for (Path p : archivos.filter(a -> a.toString().endsWith(".java")).toList()) {
                String texto = Files.readString(p);
                if (Pattern.compile("libro\\s*\\.registrar(Vinculada)?\\(")
                        .matcher(texto)
                        .find()) {
                    hallados.put(p.getFileName().toString().replace(".java", ""), texto);
                }
            }
        }
        assertThat(hallados.keySet()).isEqualTo(QUIEN_ESCRIBE.keySet());
        hallados.forEach((quien, texto) ->
                assertThat(NADIE_LOS_ESCRIBE).as(quien).noneMatch(tipo -> texto.contains("\"" + tipo + "\"")));
        // La forma corta no enlaza asiento: nadie del servicio la usa.
        assertThat(hallados.values()).noneMatch(texto -> Pattern.compile("libro\\s*\\.registrar\\(")
                .matcher(texto)
                .find());
    }

    @Test
    @DisplayName("cada tipo con asiento tiene una prueba que lo ejecuta y lo exige")
    void probados() throws IOException {
        for (String prueba : new TreeSet<>(CON_ASIENTO.values())) {
            assertThat(leer(PRUEBAS + prueba + ".java")).as(prueba).contains("Asentado.exigir(");
        }
        for (String prueba : new TreeSet<>(ESPERAN_LA_CUENTA.values())) {
            assertThat(leer(PRUEBAS + prueba + ".java")).as(prueba).contains("Asentado.exigir(");
        }
        assertThat(leer(PRUEBAS + "CU12RescateSinCuentaTest.java")).contains("AP-CU24-02", "Asentado.exigirQueFalte(");
    }

    private static Set<String> delCatalogo() throws IOException {
        var lista = Pattern.compile("ck_transaccion_billetera_tipo CHECK \\(tipo IN \\((.*?)\\)\\)", Pattern.DOTALL)
                .matcher(leer("sql/10_tablas/10_billetera_custodia/transaccion_billetera.sql"));
        assertThat(lista.find()).isTrue();
        return Pattern.compile("'([A-Z0-9_]+)'")
                .matcher(lista.group(1))
                .results()
                .map(r -> r.group(1))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static String leer(String ruta) throws IOException {
        return Files.readString(raiz().resolve(ruta));
    }

    private static Path raiz() {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(p.resolve("docker-compose.coolify.yml"))) {
            p = p.getParent();
        }
        return p;
    }
}
