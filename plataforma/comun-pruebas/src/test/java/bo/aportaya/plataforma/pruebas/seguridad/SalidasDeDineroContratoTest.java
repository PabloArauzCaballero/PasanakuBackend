package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;

/**
 * E17 H1.S1.M10 · Toda ruta que saca plata pide segundo factor o esta exceptuada con su motivo. Lee los contratos: una ruta
 * nueva que cambia estado en un servicio que mueve plata (o que en otro servicio se llama como una salida) hace fallar esta
 * prueba hasta que alguien la declare en {@link SalidasDeDineroDeclaradas}. No prueba que el servidor exija el codigo: eso lo
 * prueban las pruebas de cada caso de uso.
 */
class SalidasDeDineroContratoTest {

    private static final Set<String> SERVICIOS_QUE_MUEVEN_PLATA = Set.of(
            "aportes", "entregas", "erp", "garantia", "inversiones", "nucleo-financiero", "publicidad", "tarifas");
    private static final Pattern SUENA_A_SALIDA =
            Pattern.compile("(?i)retiro|transfer|pagar|desembols|compra|reembols|devol|debit");

    private static MapaDeSeguridad mapa;
    private static List<Operacion> operaciones;

    @BeforeAll
    static void leer() {
        mapa = MapaDeSeguridad.delRepositorio();
        operaciones = mapa.operaciones();
    }

    @Test
    @DisplayName(
            "Dada cada ruta que puede sacar plata · Cuando se la busca en la declaracion · Entonces esta una sola vez")
    void todaRutaEstaDeclarada() {
        assertThat(candidatas(operaciones).filtrar(o -> veces(clave(o)) != 1))
                .as("ruta sin declarar (o declarada dos veces) en SalidasDeDineroDeclaradas")
                .isEmpty();
    }

    @Test
    @DisplayName("Dada una ruta nueva que saca plata y nadie declaro · Cuando corre la prueba · Entonces la senala")
    void unaRutaNuevaHaceFallar() {
        var nueva = new Operacion(
                "nucleo-financiero", "post", "/billetera/salida-nueva", "sacarPorOtraVia", List.of(), List.of());
        var enOtroServicio = new Operacion("grupos", "post", "/grupos/pago", "pagarAlguienNuevo", List.of(), List.of());

        assertThat(candidatas(List.of(nueva, enOtroServicio)).filtrar(o -> veces(clave(o)) != 1))
                .containsExactly("nucleo-financiero/sacarPorOtraVia", "grupos/pagarAlguienNuevo");
    }

    @Test
    @DisplayName("rechaza: una declaracion de una ruta que ya no existe")
    void nadaDeclaradoDeMas() {
        Set<String> existen = candidatas(operaciones).operaciones().stream()
                .map(SalidasDeDineroContratoTest::clave)
                .collect(Collectors.toSet());
        List<String> declaradas = new ArrayList<>(SalidasDeDineroDeclaradas.CON_SEGUNDO_FACTOR);
        declaradas.addAll(SalidasDeDineroDeclaradas.EXCEPTUADAS.keySet());
        declaradas.addAll(SalidasDeDineroDeclaradas.NO_SACAN_PLATA);

        assertThat(declaradas).filteredOn(d -> !existen.contains(d)).isEmpty();
    }

    @Test
    @DisplayName("rechaza: una ruta declarada con segundo factor cuyo contrato no recibe la evidencia")
    void lasDeSegundoFactorReciben() {
        assertThat(candidatas(operaciones)
                        .filtrar(o ->
                                SalidasDeDineroDeclaradas.CON_SEGUNDO_FACTOR.contains(clave(o)) && !recibeEvidencia(o)))
                .isEmpty();
    }

    @Test
    @DisplayName("toda excepcion dice su motivo")
    void todaExcepcionTieneMotivo() {
        assertThat(SalidasDeDineroDeclaradas.EXCEPTUADAS.values()).allMatch(motivo -> motivo.length() >= 30);
    }

    private record Candidatas(List<Operacion> operaciones) {
        List<String> filtrar(java.util.function.Predicate<Operacion> cual) {
            return operaciones.stream()
                    .filter(cual)
                    .map(SalidasDeDineroContratoTest::clave)
                    .toList();
        }
    }

    private static Candidatas candidatas(List<Operacion> todas) {
        return new Candidatas(todas.stream()
                .filter(Operacion::cambiaEstado)
                .filter(o -> SERVICIOS_QUE_MUEVEN_PLATA.contains(o.servicio())
                        || SUENA_A_SALIDA.matcher(o.id()).find())
                .toList());
    }

    private static String clave(Operacion operacion) {
        return operacion.servicio() + "/" + operacion.id();
    }

    private static int veces(String clave) {
        return (SalidasDeDineroDeclaradas.CON_SEGUNDO_FACTOR.contains(clave) ? 1 : 0)
                + (SalidasDeDineroDeclaradas.EXCEPTUADAS.containsKey(clave) ? 1 : 0)
                + (SalidasDeDineroDeclaradas.NO_SACAN_PLATA.contains(clave) ? 1 : 0);
    }

    /** Busca la propiedad en el cuerpo del pedido, siguiendo las referencias. */
    private static boolean recibeEvidencia(Operacion operacion) {
        Map<?, ?> contrato = contrato(operacion.servicio());
        Object ruta = ((Map<?, ?>) contrato.get("paths")).get(operacion.ruta());
        Object cuerpo = ((Map<?, ?>) ((Map<?, ?>) ruta).get(operacion.metodo())).get("requestBody");
        return tieneEvidencia(contrato, cuerpo, 0);
    }

    private static boolean tieneEvidencia(Map<?, ?> contrato, Object nodo, int salto) {
        if (salto > 12) {
            return false;
        }
        if (nodo instanceof List<?> lista) {
            return lista.stream().anyMatch(n -> tieneEvidencia(contrato, n, salto + 1));
        }
        if (!(nodo instanceof Map<?, ?> mapaDeNodo)) {
            return false;
        }
        if (mapaDeNodo.get("$ref") instanceof String referencia) {
            Object destino = contrato;
            for (String parte : referencia.substring(2).split("/")) {
                destino = ((Map<?, ?>) destino).get(parte);
            }
            return tieneEvidencia(contrato, destino, salto + 1);
        }
        return mapaDeNodo.containsKey("evidenciaMfa")
                || mapaDeNodo.values().stream().anyMatch(n -> tieneEvidencia(contrato, n, salto + 1));
    }

    private static Map<?, ?> contrato(String servicio) {
        var archivo =
                mapa.raiz().resolve("servicios/%s/src/main/resources/openapi/%s.yaml".formatted(servicio, servicio));
        var opciones = new LoaderOptions();
        opciones.setCodePointLimit(20_000_000);
        try (var lector = Files.newBufferedReader(archivo)) {
            return new Yaml(opciones).load(lector);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
