package bo.aportaya.nucleofinanciero.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Condicion 151 · nada nuevo mueve la custodia sin que alguien decida como cuenta. {@code fn_ops_diferencia_de_custodia} compara lo
 * que hay con lo que tiene que haber; una cuenta o un hecho contable que no conoce haria sonar la alarma sin motivo, o taparia un
 * faltante. Si esta prueba falla, hay que clasificar lo nuevo en la funcion o anotar aca por que queda sin explicar.
 */
class CustodiaClasificadaTest {

    /** Cuentas que la funcion no suma. Lo que entre o salga de la custodia contra ellas aparece sin explicar, a proposito. */
    private static final Map<String, String> SIN_EXPLICAR = Map.ofEntries(
            Map.entry("1.1.03", "efectivo en puntos: ningun asiento lo usa"),
            Map.entry("1.1.04", "banco propio de la empresa: la base no deja mezclarlo con la custodia (R-CTB-24)"),
            Map.entry("1.2.03", "publicidad por cobrar: es de la empresa y no pasa por la custodia (R-CTB-24)"),
            Map.entry("1.3.01", "activo fijo"),
            Map.entry("1.3.02", "activo fijo"),
            Map.entry("1.3.03", "activo fijo"),
            Map.entry("1.3.51", "depreciacion"),
            Map.entry("1.3.52", "depreciacion"),
            Map.entry("1.3.53", "depreciacion"),
            Map.entry("2.3.01", "proveedores de la empresa: no se pagan con plata de la custodia"),
            Map.entry("3.1.01", "capital"),
            Map.entry("3.2.01", "resultados: un cierre de año que traiga aca los ingresos cambia lo que se espera"),
            Map.entry("4.2.01", "publicidad: es de la empresa y no pasa por la custodia (R-CTB-24)"),
            Map.entry("5.1.01", "gasto de la empresa"),
            Map.entry("5.1.02", "gasto de la empresa"),
            Map.entry("5.2.01", "perdida: si sale de la custodia tiene que avisar"),
            Map.entry("5.2.02", "devolucion a clientes: si sale de la custodia tiene que avisar"),
            Map.entry("5.3.01", "gasto de la empresa"),
            Map.entry("5.3.02", "gasto de la empresa"));

    /** Los hechos contables que se miraron al hacer la cuenta. Uno nuevo, como el traspaso de comisiones, no esta. */
    private static final Set<String> HECHOS = Set.of(
            "PAGO",
            "ENTREGA",
            "COBERTURA",
            "COMISION",
            "BILLETERA",
            "AJUSTE",
            "COBRO_CXC",
            "DEPRECIACION_ACTIVO",
            "FACTURA_PROVEEDOR",
            // Los del ERP: la plata de la empresa no toca la custodia, y la base rechaza un asiento que las mezcle
            // (R-CTB-24).
            "PAGO_PROVEEDOR",
            "CUENTA_POR_COBRAR",
            "COBRO_ERP",
            "NOTA_DE_CREDITO");

    private static final Set<String> CUENTAS_LOGICAS = Set.of(
            "FONDO_DE_GARANTIA",
            "FONDO_DEL_GRUPO",
            "POZO_DEL_GRUPO",
            "CUENTA_POR_COBRAR_AL_MOROSO",
            "CAJA_CUSTODIA_POR_LIQUIDAR",
            "POZO_GRUPO",
            "DESEMBOLSO_CONFIRMADO",
            "SALDO_USUARIOS",
            "SALDO_GRUPOS",
            "COMISIONES_POR_COBRAR",
            "INGRESO_COMISIONES",
            "IMPUESTO_POR_PAGAR",
            // 2.1.04, y la funcion ya la suma como ajena: la plata entro a la custodia y se le debe a alguien (CU-173,
            // CU-174).
            "PAGOS_POR_APLICAR",
            "CUSTODIA_DE_PAGOS", // 1.1.01, la custodia misma
            // Las del ERP, todas de la empresa (R-CTB-24).
            "BANCO_PROPIO",
            "GASTO_DE_COMPRAS",
            "INGRESO_FACTURA_PUBLICIDAD",
            "INGRESO_OTRO",
            "INGRESO_VENTA_SERVICIO",
            "POR_COBRAR_FACTURA_PUBLICIDAD",
            "POR_COBRAR_OTRO",
            "POR_COBRAR_VENTA_SERVICIO",
            "PROVEEDORES_POR_PAGAR",
            "DEDUCCION_AJUSTE_ACORDADO",
            "DEDUCCION_APORTE_PROPIO_DEL_PERIODO",
            "DEDUCCION_COMISION_PLATAFORMA",
            "DEDUCCION_COSTO_TRANSFERENCIA",
            "DEDUCCION_DEUDA_VENCIDA_PROPIA",
            "DEDUCCION_RECARGO_MORA_PROPIO",
            "DEDUCCION_REPOSICION_FONDO_GARANTIA",
            "DEDUCCION_RETENCION_IMPUESTO",
            // CU-245: sin codigo hasta que lo diga Contabilidad. Al definirlos hay que mirar la cuenta que elijan aca
            // arriba: si lo
            // recuperado entra a la custodia, la diferencia tiene que explicarlo.
            "RESTITUCION_COBRADA",
            "RESTITUCION_POR_DEVOLVER",
            "RESTITUCION_PERDIDA");

    @Test
    @DisplayName("toda cuenta de movimiento del plan esta en la funcion o anotada como sin explicar, y no en las dos")
    void cuentas() throws IOException {
        var plan = new TreeSet<String>();
        deMovimiento(new ObjectMapper().readTree(leer("infra/seeders/minimos/01-plan-de-cuentas.json")), plan);
        String sql = leer("docs/Restricciones.md");
        int inicio = sql.indexOf("FUNCTION fn_ops_diferencia_de_custodia()");
        Set<String> enLaFuncion =
                hallar("'(\\d\\.\\d\\.\\d\\d)'", sql.substring(inicio, sql.indexOf("LANGUAGE sql", inicio)));

        assertThat(enLaFuncion).isNotEmpty().doesNotContainAnyElementsOf(SIN_EXPLICAR.keySet());
        var clasificadas = new TreeSet<>(enLaFuncion);
        clasificadas.addAll(SIN_EXPLICAR.keySet());
        assertThat(clasificadas).isEqualTo(plan);
    }

    @Test
    @DisplayName("R-CTB-24 separa de la empresa todas las cuentas que la funcion suma, y ninguna de las que no suma")
    void lasMasasSonLasMismas() throws IOException {
        String sql = leer("docs/Restricciones.md");
        var regla = Pattern.compile("codigo ~ '(\\^\\(1.*?)'")
                .matcher(sql.substring(sql.indexOf("FUNCTION fn_ctb_masas_separadas()")));
        assertThat(regla.find()).isTrue();
        Pattern deLaGente = Pattern.compile(regla.group(1));
        int inicio = sql.indexOf("FUNCTION fn_ops_diferencia_de_custodia()");
        assertThat(hallar("'(\\d\\.\\d\\.\\d\\d)'", sql.substring(inicio, sql.indexOf("LANGUAGE sql", inicio))))
                .allMatch(cuenta -> deLaGente.matcher(cuenta).find());
        assertThat(SIN_EXPLICAR.keySet())
                // El efectivo en puntos de atencion es de la gente aunque la funcion no lo sume: hoy nadie lo usa.
                .filteredOn(cuenta -> deLaGente.matcher(cuenta).find())
                .containsExactly("1.1.03");
    }

    @Test
    @DisplayName("un hecho contable nuevo no entra sin mirar que le hace a la custodia")
    void hechos() {
        assertThat(Arrays.stream(OrigenAsiento.values()).map(Enum::name).collect(Collectors.toSet()))
                .isEqualTo(HECHOS);
    }

    @Test
    @DisplayName("una cuenta logica nueva tampoco")
    void cuentasLogicas() throws IOException {
        String yml = leer("servicios/nucleo-financiero/src/main/resources/application.yml");
        assertThat(hallar("(?m)^      ([A-Z_]+):\\s*$", yml.substring(yml.indexOf("cuentas-logicas:"))))
                .isEqualTo(CUENTAS_LOGICAS);
    }

    private static void deMovimiento(JsonNode nodo, Set<String> codigos) {
        if (nodo.path("es_cuenta_de_movimiento").asBoolean()) {
            codigos.add(nodo.path("codigo").asText());
        }
        nodo.forEach(hijo -> deMovimiento(hijo, codigos));
    }

    private static Set<String> hallar(String patron, String texto) {
        return Pattern.compile(patron)
                .matcher(texto)
                .results()
                .map(m -> m.group(1))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static String leer(String ruta) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(p.resolve(ruta))) {
            p = p.getParent();
        }
        return Files.readString(p.resolve(ruta));
    }
}
