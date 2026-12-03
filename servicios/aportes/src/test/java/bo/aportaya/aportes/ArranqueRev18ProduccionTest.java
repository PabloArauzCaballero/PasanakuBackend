package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * REV-18 (revisora independiente) · ataque: ARRANCAR el proceso real de aportes con el perfil {@code production}. Si
 * arranca con la pasarela simulada, las rutas {@code /qr/simulador/**} podrian existir en produccion. Lo esperado: el
 * arranque se niega (GuardiaDePasarelaSimulada con modo simulada; PasarelaRealNoImplementada con modo real), asi que
 * en produccion no hay proceso que exponga el simulador.
 */
@Timeout(180)
class ArranqueRev18ProduccionTest {

    private static Throwable arrancar(String perfil, String modo) {
        var contenedor = BaseDePrueba.contenedor();
        var props = new java.util.HashMap<String, Object>(Map.of(
                "spring.datasource.url", contenedor.getJdbcUrl(),
                "spring.datasource.username", contenedor.getUsername(),
                "spring.datasource.password", contenedor.getPassword(),
                "spring.kafka.bootstrap-servers", "localhost:9092",
                "aportaya.jwt.jwks-uri", "http://identidad:8080/.well-known/jwks.json",
                "SEGURIDAD_PIMIENTA", "pimienta-de-prueba",
                "APORTES_WEBHOOK_SECRETO", "secreto-webhook-solo-para-el-arranque-de-prueba",
                "server.port", "0"));
        if (modo != null) {
            props.put("aportaya.aportes.pasarela.modo", modo);
        }
        return catchThrowable(() -> {
            try (var ctx = new SpringApplicationBuilder(Aplicacion.class)
                    .profiles(perfil)
                    .web(WebApplicationType.SERVLET)
                    .run(props.entrySet().stream()
                            .map(e -> "--" + e.getKey() + "=" + e.getValue())
                            .toArray(String[]::new))) {
                boolean hay = ctx.getBeansOfType(bo.aportaya.aportes.web.PasarelaSimuladaController.class)
                                .size()
                        > 0;
                throw new AssertionError("ARRANCO con perfil " + perfil + " modo " + modo + "; simulador=" + hay);
            }
        });
    }

    private static String cadena(Throwable t) {
        var sb = new StringBuilder();
        for (Throwable x = t; x != null; x = x.getCause()) {
            sb.append(x.getClass().getSimpleName())
                    .append(": ")
                    .append(x.getMessage())
                    .append('\n');
        }
        return sb.toString();
    }

    @Test
    @DisplayName("REV-18 production sin modo (defecto simulada) -> el arranque se niega por la guardia")
    void produccionPorDefectoNoArranca() {
        String c = cadena(arrancar("production", null));
        System.out.println("REV18 production/defecto:\n" + c);
        assertThat(c).contains("fuera de los perfiles local/test").doesNotContain("ARRANCO");
    }

    @Test
    @DisplayName("REV-18 staging con modo simulada -> el arranque se niega por la guardia")
    void stagingNoArranca() {
        String c = cadena(arrancar("staging", "simulada"));
        System.out.println("REV18 staging/simulada:\n" + c);
        assertThat(c).contains("fuera de los perfiles local/test").doesNotContain("ARRANCO");
    }

    @Test
    @DisplayName("REV-18 production con modo real -> no arranca (no hay adaptador real) y nunca con el simulador")
    void produccionRealNoArranca() {
        String c = cadena(arrancar("production", "real"));
        System.out.println("REV18 production/real:\n" + c);
        assertThat(c).doesNotContain("simulador=true");
    }
}
