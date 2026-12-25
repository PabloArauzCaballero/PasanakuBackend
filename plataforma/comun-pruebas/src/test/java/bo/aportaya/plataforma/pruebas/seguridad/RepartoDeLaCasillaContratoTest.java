package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * Condicion 158 · identidad y notificaciones mandan por la misma casilla y cada uno cuenta lo suyo. Lo que ninguno puede ver
 * solo es la suma: se cuida aca, en los valores por omision, en los del despliegue y en los de la alarma.
 */
class RepartoDeLaCasillaContratoTest {

    /** Lo que admite una cuenta @gmail.com en 24 horas (support.google.com/mail/answer/22839, leido el 2026-12-25). */
    private static final int DE_LA_CASILLA = 500;

    private static final String NOTIFICACIONES = "NOTIFICACIONES_CORREO_TOPE_DIARIO";
    private static final Map<String, String> PARAMETRO = Map.of(
            NOTIFICACIONES,
            "correo_tope",
            "IDENTIDAD_CORREO_ALTA",
            "correo_identidad_alta",
            "IDENTIDAD_CORREO_RECUPERACION",
            "correo_identidad_recuperacion",
            "IDENTIDAD_CORREO_INGRESO",
            "correo_identidad_ingreso",
            "IDENTIDAD_CORREO_DINERO",
            "correo_identidad_dinero",
            "IDENTIDAD_CORREO_SOCIO",
            "correo_identidad_socio",
            "IDENTIDAD_CORREO_INTERNO",
            "correo_identidad_interno");

    private static Path raiz;

    @BeforeAll
    static void ubicar() {
        raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("servicios"))) {
            raiz = raiz.getParent();
        }
    }

    private static int porOmision(String archivo, String variable) throws IOException {
        Matcher valor = Pattern.compile(Pattern.quote("${" + variable + ":") + "-?(\\d+)}")
                .matcher(Files.readString(raiz.resolve(archivo)));
        assertThat(valor.find()).as(variable + " en " + archivo).isTrue();
        return Integer.parseInt(valor.group(1));
    }

    private static String configuracionDe(String variable) {
        return "servicios/" + (variable.equals(NOTIFICACIONES) ? "notificaciones" : "identidad")
                + "/src/main/resources/application.yml";
    }

    @Test
    @DisplayName("cuadre: lo que mandan los dos servicios queda por debajo de lo que admite la casilla")
    void laSumaEntra() throws IOException {
        int suma = 0;
        int desplegada = 0;
        for (String variable : PARAMETRO.keySet()) {
            suma += porOmision(configuracionDe(variable), variable);
            desplegada += porOmision("docker-compose.coolify.yml", variable);
        }
        assertThat(suma).isLessThan(DE_LA_CASILLA).isEqualTo(desplegada);
    }

    @Test
    @DisplayName("cuadre: la alarma mide contra los mismos topes")
    void laAlarmaMideLoMismo() throws IOException {
        Map<String, Object> reglas = new Yaml().load(Files.readString(raiz.resolve("despliegue/alertas/reglas.yml")));
        Map<?, ?> parametros = (Map<?, ?>) reglas.get("parametros");
        for (String variable : List.copyOf(PARAMETRO.keySet())) {
            assertThat(parametros.get(PARAMETRO.get(variable)))
                    .as(variable)
                    .isEqualTo(porOmision(configuracionDe(variable), variable));
        }
        String porRed = "IDENTIDAD_CORREO_ALTA_POR_RED";
        assertThat(parametros.get("correo_identidad_alta_por_red"))
                .isEqualTo(porOmision(configuracionDe(porRed), porRed));
    }
}
