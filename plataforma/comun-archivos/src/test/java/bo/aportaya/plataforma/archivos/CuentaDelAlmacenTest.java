package bo.aportaya.plataforma.archivos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Contra un doble HTTP del almacen que responde como S3. Contra MinIO real lo prueba {@code cuentas-del-almacen.sh comprobar}. */
class CuentaDelAlmacenTest {

    private static final String TODO = "";

    private HttpServer servidor;
    private Set<String> lista = Set.of();
    private Set<String> lee = Set.of();
    private String rechazo = "AccessDenied";

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", pedido -> {
            String consulta = pedido.getRequestURI().getRawQuery();
            byte[] cuerpo;
            int estado;
            if ("HEAD".equals(pedido.getRequestMethod())) {
                String carpeta = pedido.getRequestURI().getPath().split("/")[2];
                estado = lee.contains(carpeta) ? 200 : 403;
                pedido.getResponseHeaders().add("Last-Modified", "Fri, 25 Dec 2026 00:00:00 GMT");
                pedido.sendResponseHeaders(estado, -1);
                pedido.close();
                return;
            } else if (consulta != null && consulta.contains("location")) {
                estado = 200;
                cuerpo = bytes(
                        "<LocationConstraint xmlns=\"http://s3.amazonaws.com/doc/2006-03-01/\"></LocationConstraint>");
            } else if (lista.contains(prefijo(consulta))) {
                estado = 200;
                cuerpo = bytes("<ListBucketResult xmlns=\"http://s3.amazonaws.com/doc/2006-03-01/\"><Name>b</Name>"
                        + "<IsTruncated>false</IsTruncated></ListBucketResult>");
            } else {
                estado = 403;
                cuerpo = bytes("<Error><Code>" + rechazo + "</Code><Message>no</Message></Error>");
            }
            pedido.getResponseHeaders().add("Content-Type", "application/xml");
            pedido.sendResponseHeaders(estado, cuerpo.length);
            pedido.getResponseBody().write(cuerpo);
            pedido.close();
        });
        servidor.start();
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
    }

    private static byte[] bytes(String texto) {
        return texto.getBytes(StandardCharsets.UTF_8);
    }

    private static String prefijo(String consulta) {
        return Arrays.stream(consulta.split("&"))
                .filter(p -> p.startsWith("prefix="))
                .map(p -> URLDecoder.decode(p.substring(7), StandardCharsets.UTF_8))
                .findFirst()
                .orElse(TODO);
    }

    private String url() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    private CuentaDelAlmacen deKyc() {
        return new CuentaDelAlmacen(url(), "svc-kyc", "clave-sintetica", "aportaya-archivos", "identidad");
    }

    @Test
    @DisplayName("correcto: alcanza su carpeta y ninguna otra, arranca")
    void soloLaSuya() {
        lista = Set.of("identidad/");
        lee = Set.of("identidad");
        assertThatCode(() -> deKyc().afterPropertiesSet()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("invalido: la cuenta principal ve todo, no arranca y dice que carpetas")
    void laPrincipal() {
        lista = Set.of(
                TODO,
                "chat/",
                "comprobante/",
                "factura/",
                "identidad/",
                "paginas-de-enlaces/",
                "perfil/",
                "reporte/",
                "socios/");
        assertThatThrownBy(() -> deKyc().afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(
                        "carpetas ajenas: todas, chat, comprobante, factura, paginas-de-enlaces, perfil, reporte, socios")
                .hasMessageNotContaining("clave-sintetica");
    }

    @Test
    @DisplayName("limite: una sola carpeta de mas, aunque no se pueda listar, no arranca")
    void leeSinListar() {
        lista = Set.of("identidad/");
        lee = Set.of("identidad", "socios");
        assertThatThrownBy(() -> deKyc().afterPropertiesSet()).hasMessageContaining("alcanza carpetas ajenas: socios");
    }

    @Test
    @DisplayName("un servicio con dos carpetas: arranca si alcanza las dos, no con una sola ni con una de mas")
    void dosCarpetas() {
        var publicidad = new CuentaDelAlmacen(url(), "u", "x", "aportaya-archivos", "socios", "paginas-de-enlaces");
        lista = Set.of("socios/", "paginas-de-enlaces/");
        lee = Set.of("socios", "paginas-de-enlaces");
        assertThatCode(publicidad::afterPropertiesSet).doesNotThrowAnyException();
        lista = Set.of("socios/");
        assertThatThrownBy(publicidad::afterPropertiesSet)
                .hasMessageContaining("su propia carpeta: paginas-de-enlaces");
        lista = Set.of("socios/", "paginas-de-enlaces/", "perfil/");
        assertThatThrownBy(publicidad::afterPropertiesSet).hasMessageContaining("alcanza carpetas ajenas: perfil");
    }

    @Test
    @DisplayName("limite: la configuracion separa con comas las carpetas de un servicio")
    void dosCarpetasPorConfiguracion() {
        lista = Set.of("socios/", "paginas-de-enlaces/");
        servicio("production")
                .withPropertyValues("aportaya.archivos.carpeta=paginas-de-enlaces,socios")
                .run(c -> assertThat(c).hasNotFailed().hasSingleBean(CuentaDelAlmacen.class));
    }

    @Test
    @DisplayName("invalido: no alcanza ni la suya, no arranca")
    void niLaSuya() {
        assertThatThrownBy(() -> deKyc().afterPropertiesSet()).hasMessageContaining("su propia carpeta: identidad");
    }

    @ParameterizedTest
    @ValueSource(strings = {"InvalidAccessKeyId", "SignatureDoesNotMatch", "NoSuchBucket"})
    @DisplayName("invalido: el almacen no reconoce la cuenta, no arranca")
    void cuentaRechazada(String codigo) {
        rechazo = codigo;
        assertThatThrownBy(() -> deKyc().afterPropertiesSet()).hasMessageContaining("rechaza la cuenta");
    }

    @Test
    @DisplayName("limite: con el almacen caido arranca igual, porque no se puede saber")
    void almacenCaido() {
        var cuenta = deKyc();
        servidor.stop(0);
        assertThatCode(cuenta::afterPropertiesSet).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("invalido: sin cuenta o sin carpeta declarada, no arranca")
    void sinConfigurar() {
        assertThatThrownBy(() ->
                        new CuentaDelAlmacen(url(), "", "x", "aportaya-archivos", "identidad").afterPropertiesSet())
                .hasMessageContaining("ARCHIVOS_USUARIO");
        assertThatThrownBy(() ->
                        new CuentaDelAlmacen(url(), "u", " ", "aportaya-archivos", "identidad").afterPropertiesSet())
                .hasMessageContaining("ARCHIVOS_CLAVE");
        assertThatThrownBy(() -> new CuentaDelAlmacen(url(), "u", "x", "aportaya-archivos", "").afterPropertiesSet())
                .hasMessageContaining("aportaya.archivos.carpeta");
        assertThatThrownBy(() -> new CuentaDelAlmacen(url(), "u", "x", "b", "identidad").afterPropertiesSet())
                .hasMessageContaining("no es valida");
    }

    private ApplicationContextRunner servicio(String perfiles) {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ConfiguracionDeLaCuentaDelAlmacen.class))
                .withPropertyValues(
                        "aportaya.archivos.url=" + url(),
                        "aportaya.archivos.usuario=u",
                        "aportaya.archivos.clave=x",
                        "aportaya.archivos.bucket=aportaya-archivos",
                        "aportaya.archivos.carpeta=identidad",
                        "spring.profiles.active=" + perfiles)
                .withInitializer(c -> {
                    if (!perfiles.isEmpty()) {
                        c.getEnvironment().setActiveProfiles(perfiles.split(","));
                    }
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"production", "staging", "prod", "LOCAL", "local,production", ""})
    @DisplayName("invalido: con cualquier perfil que no sea de prueba, una cuenta amplia no deja arrancar")
    void exigeFueraDePrueba(String perfiles) {
        lista = Set.of(TODO, "identidad/");
        servicio(perfiles)
                .run(c -> assertThat(c).getFailure().rootCause().hasMessageContaining("alcanza carpetas ajenas"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "test", "local,test"})
    @DisplayName("correcto: en local y test se usa la cuenta de desarrollo, sin comprobar")
    void noEnPrueba(String perfiles) {
        servicio(perfiles).run(c -> assertThat(c).hasNotFailed().doesNotHaveBean(CuentaDelAlmacen.class));
    }

    @Test
    @DisplayName("limite: sin direccion de almacen no hay nada que comprobar")
    void sinAlmacen() {
        servicio("production")
                .withPropertyValues("aportaya.archivos.url=")
                .run(c -> assertThat(c).hasNotFailed().doesNotHaveBean(CuentaDelAlmacen.class));
    }

    @Test
    @DisplayName("el guion que crea las cuentas, los servicios y esta clase nombran las mismas carpetas")
    void unaSolaLista() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.exists(raiz.resolve("settings.gradle.kts"))) {
            raiz = raiz.getParent();
        }
        String guion = Files.readString(raiz.resolve("despliegue/host/cuentas-del-almacen.sh"));
        assertThat(guion).contains("CARPETAS=\"" + String.join(" ", CuentaDelAlmacen.CARPETAS) + "\"");
        assertThat(guion).contains("CENTINELA=" + CuentaDelAlmacen.CENTINELA);
        assertThat(Arrays.stream(AmbitoArchivo.values()).map(AmbitoArchivo::prefijo))
                .allMatch(CuentaDelAlmacen.CARPETAS::contains);
        for (String par : new String[] {
            "kyc:identidad",
            "identidad:perfil",
            "publicidad:paginas-de-enlaces+socios",
            "conversaciones:chat",
            "erp:factura"
        }) {
            assertThat(guion).contains(par + ":");
            String[] p = par.split(":");
            Path recursos = raiz.resolve("servicios/" + p[0] + "/src/main/resources");
            try (var archivos = Files.list(recursos)) {
                for (Path yml : archivos.filter(a -> a.getFileName().toString().matches("application.*\\.yml"))
                        .toList()) {
                    String texto = Files.readString(yml);
                    if (texto.contains("${ARCHIVOS_CLAVE")) {
                        assertThat(texto).as(yml.toString()).contains("carpeta: " + p[1].replace('+', ',') + " ");
                    }
                }
            }
        }
    }
}
