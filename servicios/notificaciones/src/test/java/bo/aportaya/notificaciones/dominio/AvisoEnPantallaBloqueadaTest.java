package bo.aportaya.notificaciones.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El texto del push se contrasta con el catalogo REAL de eventos ({@code infra/seeders/minimos}), no con una copia. */
class AvisoEnPantallaBloqueadaTest {

    private static final List<String> SEMILLAS = List.of("15-eventos-y-plantillas.json", "31-plantillas-del-chat.json");

    private static Set<String> eventosConPush() throws Exception {
        Set<String> tipos = new TreeSet<>();
        for (String semilla : SEMILLAS) {
            Path ruta = Path.of(System.getProperty("user.dir"))
                    .resolve("../../infra/seeders/minimos/" + semilla)
                    .normalize();
            for (JsonNode bloque : new ObjectMapper().readTree(ruta.toFile()).path("bloques")) {
                if (!"evento_notificable".equals(bloque.path("tabla").asText())) {
                    continue;
                }
                for (JsonNode fila : bloque.path("filas")) {
                    if (List.of(fila.path("canales_permitidos").asText().split(","))
                            .contains("PUSH")) {
                        tipos.add(fila.path("tipo").asText());
                    }
                }
            }
        }
        return tipos;
    }

    @Test
    @DisplayName("Correcto: todo evento del catalogo que sale por push tiene su propio texto y su destino")
    void todosTienenTexto() throws Exception {
        Set<String> tipos = eventosConPush();
        assertThat(tipos).hasSizeGreaterThan(30);
        Set<String> textos = new HashSet<>();
        for (String tipo : tipos) {
            var aviso = AvisoEnPantallaBloqueada.de(tipo);
            assertThat(aviso).as(tipo).isPresent();
            assertThat(textos.add(aviso.get().titulo()))
                    .as("titulo repetido: " + tipo)
                    .isTrue();
        }
    }

    @Test
    @DisplayName("Limite: ningun texto lleva cifras, moneda ni variables, y entra en la pantalla bloqueada")
    void sinDatos() throws Exception {
        for (String tipo : eventosConPush()) {
            var aviso = AvisoEnPantallaBloqueada.de(tipo).orElseThrow();
            assertThat(aviso.titulo() + " " + aviso.cuerpo())
                    .as(tipo)
                    .doesNotContainPattern("[0-9{}%$]")
                    .doesNotContainPattern("\\b(Bs|BOB|USD)\\b");
            assertThat(aviso.titulo().length()).as(tipo).isLessThanOrEqualTo(40);
            assertThat(aviso.cuerpo().length()).as(tipo).isLessThanOrEqualTo(90);
        }
    }

    @Test
    @DisplayName("Limite: los avisos de deuda, sancion o restriccion no lo dicen en la pantalla bloqueada")
    void loSensibleVaEnNeutro() {
        for (String tipo : List.of(
                "APORTE_VENCIDO",
                "MORA_APLICADA",
                "COBERTURA_APLICADA",
                "PROMESA_DE_PAGO_POR_VENCER",
                "PLAN_REGULARIZACION_APROBADO",
                "CUENTA_RESTRINGIDA_CUMPLIMIENTO",
                "DESCARGO_HABILITADO",
                "SANCION_NOTIFICADA")) {
            var aviso = AvisoEnPantallaBloqueada.de(tipo).orElseThrow();
            assertThat((aviso.titulo() + " " + aviso.cuerpo()).toLowerCase(java.util.Locale.ROOT))
                    .as(tipo)
                    .doesNotContain("mora", "deuda", "vencid", "sanci", "restring", "pago", "descargo", "garant");
        }
    }

    @Test
    @DisplayName("Limite: recibir la bolsa o una transferencia no se anuncia en la pantalla bloqueada")
    void recibirPlataVaEnNeutro() {
        for (String tipo : List.of("ENTREGA_ACREDITADA", "TRANSFERENCIA_RECIBIDA")) {
            var aviso = AvisoEnPantallaBloqueada.de(tipo).orElseThrow();
            assertThat((aviso.titulo() + " " + aviso.cuerpo()).toLowerCase(java.util.Locale.ROOT))
                    .as(tipo)
                    .doesNotContain("cobr", "recib", "transfer", "bolsa", "dinero", "plata", "acredit");
        }
    }

    @Test
    @DisplayName("Invalido: un hecho desconocido no tiene texto, y un destino fuera de la lista no se construye")
    void invalido() {
        assertThat(AvisoEnPantallaBloqueada.de("NO_EXISTE")).isEmpty();
        assertThat(AvisoEnPantallaBloqueada.de(null)).isEmpty();
        assertThatThrownBy(() -> new AvisoEnPantallaBloqueada("a", "b", "https://otro.sitio"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AvisoEnPantallaBloqueada("a", "b", "/billetera/retirar"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AvisoEnPantallaBloqueada(" ", "b", "/pasanaku"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName(
            "la recarga sin acreditar abre esa orden desde la bandeja; sin comprobante valido, la pantalla de siempre")
    void recargaSinAcreditarAbreSuOrden() {
        String orden = "e6000000-0000-4000-8000-000000000011";

        assertThat(AvisoEnPantallaBloqueada.rutaEnBandeja(
                        "RECARGA_SIN_ACREDITAR", java.util.Map.of("comprobante", orden)))
                .contains("/billetera/recargas/" + orden);
        assertThat(AvisoEnPantallaBloqueada.rutaEnBandeja(
                        "RECARGA_SIN_ACREDITAR", java.util.Map.of("comprobante", "../retirar")))
                .contains("/billetera/extracto");
        assertThat(AvisoEnPantallaBloqueada.rutaEnBandeja("RECARGA_ACREDITADA", java.util.Map.of("comprobante", orden)))
                .contains("/billetera/extracto");
        assertThat(AvisoEnPantallaBloqueada.esRecarga("/billetera/recargas/" + orden + "/pagar"))
                .isFalse();
    }
}
