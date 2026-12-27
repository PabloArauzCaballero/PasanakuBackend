package bo.aportaya.plataforma.web.idempotencia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.TransaccionAparte;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.seguridad.GuardiaDePermiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAntesDeRecibir;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import jakarta.servlet.MultipartConfigElement;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.util.descriptor.web.FilterDef;
import org.apache.tomcat.util.descriptor.web.FilterMap;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/**
 * E7 (C10) · una subida {@code multipart/form-data} con {@code Idempotency-Key}, con un Tomcat de verdad y PostgreSQL real.
 * MockMvc no sirve aca: arma las partes sin leer el flujo, y por eso las pruebas pasaban mientras en el servicio toda
 * subida con clave respondia 400.
 */
class IdempotenciaMultipartRepositorioTest extends BaseIdempotenciaRepositorioTest {

    private static final int TOPE = 2_000;

    private final AtomicInteger ejecuciones = new AtomicInteger();
    private volatile boolean sinPermiso;
    private Tomcat tomcat;

    @BeforeEach
    void levantar() throws Exception {
        var c = bo.aportaya.plataforma.pruebas.BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(c.getJdbcUrl(), c.getUsername(), c.getPassword());
        var gestor = new DataSourceTransactionManager(fuente);
        var datos = new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES));
        ContextoSesion ctx = ctxDe(usuarioReal());
        var sesion = new SesionDeLaPeticion() {
            @Override
            public ContextoSesion actual() {
                return ctx;
            }
        };
        var filtro = new FiltroDeIdempotenciaPersistida(
                idempotencia,
                datos,
                new TransaccionAparte(gestor),
                sesion,
                (p, r, manejador, rechazo) -> {
                    r.setStatus(rechazo instanceof OperacionRepetida ? 200 : 409);
                    return new org.springframework.web.servlet.ModelAndView();
                },
                AjustesDeIdempotencia.ninguno(),
                new PermisoAntesDeRecibir(
                        () -> p -> {
                            if (sinPermiso) {
                                throw new org.springframework.security.access.AccessDeniedException("sin permiso");
                            }
                            return new org.springframework.web.servlet.HandlerExecutionChain("subida");
                        },
                        new GuardiaDePermiso(sesion, new org.springframework.mock.env.MockEnvironment())));
        tomcat = new Tomcat();
        tomcat.setBaseDir(java.nio.file.Files.createTempDirectory("tomcat-e7").toString());
        tomcat.setPort(0);
        Context app = tomcat.addContext("", null);
        var def = new FilterDef();
        def.setFilterName("idempotencia");
        def.setFilter(filtro);
        app.addFilterDef(def);
        var mapa = new FilterMap();
        mapa.setFilterName("idempotencia");
        mapa.addURLPattern("/*");
        app.addFilterMap(mapa);
        var registro = Tomcat.addServlet(app, "subida", new HttpServlet() {
            @Override
            protected void doPost(HttpServletRequest p, HttpServletResponse r) throws IOException {
                try {
                    String texto =
                            new String(p.getPart("archivo").getInputStream().readAllBytes());
                    ejecuciones.incrementAndGet();
                    r.setContentType("application/json");
                    r.getWriter()
                            .write("{\"tipo\":\"" + p.getParameter("tipo") + "\",\"largo\":" + texto.length() + "}");
                } catch (Exception rechazada) {
                    r.setStatus(413);
                }
            }
        });
        registro.setMultipartConfigElement(new MultipartConfigElement("", TOPE, TOPE * 2, 0));
        app.addServletMappingDecoded("/subida", "subida");
        tomcat.getConnector();
        tomcat.start();
    }

    @AfterEach
    void bajar() throws Exception {
        tomcat.stop();
        tomcat.destroy();
    }

    private HttpResponse<String> subir(String clave, String separador, String contenido) throws Exception {
        String cuerpo =
                "--" + separador + "\r\nContent-Disposition: form-data; name=\"tipo\"\r\n\r\nNIT\r\n--" + separador
                        + "\r\nContent-Disposition: form-data; name=\"archivo\"; filename=\"nit.pdf\"\r\n"
                        + "Content-Type: application/pdf\r\n\r\n" + contenido + "\r\n--" + separador + "--\r\n";
        return HttpClient.newHttpClient()
                .send(
                        HttpRequest.newBuilder(URI.create("http://127.0.0.1:"
                                        + tomcat.getConnector().getLocalPort() + "/subida"))
                                .header("Idempotency-Key", clave)
                                .header("Content-Type", "multipart/form-data; boundary=" + separador)
                                .POST(HttpRequest.BodyPublishers.ofString(cuerpo))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
    }

    @Test
    @DisplayName(
            "la subida llega entera al servicio y, repetida con la misma clave y otro separador, corre una sola vez")
    void llegaEnteraYNoSeRepite() throws Exception {
        String clave = UUID.randomUUID().toString();
        var primera = subir(clave, "uno", "%PDF-1.4 sintetico");
        assertThat(primera.statusCode()).isEqualTo(200);
        assertThat(primera.body()).isEqualTo("{\"tipo\":\"NIT\",\"largo\":18}");
        var segunda = subir(clave, "otro-separador", "%PDF-1.4 sintetico");
        assertThat(segunda.statusCode()).isEqualTo(200);
        assertThat(segunda.headers().firstValue("Idempotency-Replayed")).contains("true");
        assertThat(ejecuciones).hasValue(1);
    }

    @Test
    @DisplayName(
            "la misma clave con otro archivo es conflicto; un archivo sobre el tope lo rechaza el servicio y no toma la clave")
    void otroArchivoYSobreElTope() throws Exception {
        String clave = UUID.randomUUID().toString();
        subir(clave, "uno", "%PDF-1.4 uno");
        assertThat(subir(clave, "uno", "%PDF-1.4 dos").statusCode()).isEqualTo(409);
        String otra = UUID.randomUUID().toString();
        assertThat(subir(otra, "uno", "x".repeat(TOPE + 1)).statusCode()).isEqualTo(413);
        assertThat(subir(otra, "uno", "%PDF-1.4 chico").statusCode()).isEqualTo(200);
        assertThat(ejecuciones).hasValue(2);
    }

    @Test
    @DisplayName("rechaza sin permiso: el filtro no recibe las partes ni toma la clave, y contesta el servicio")
    void sinPermisoNoRecibeLasPartes() throws Exception {
        String clave = UUID.randomUUID().toString();
        sinPermiso = true;
        // Lo que llega al servicio sin pasar por la idempotencia no trae la marca de repetida, ni la segunda vez.
        subir(clave, "uno", "%PDF-1.4 uno");
        assertThat(subir(clave, "uno", "%PDF-1.4 dos").statusCode()).isEqualTo(200);
        sinPermiso = false;
        assertThat(subir(clave, "uno", "%PDF-1.4 tres").headers().firstValue("Idempotency-Replayed"))
                .isEmpty();
        assertThat(ejecuciones).hasValue(3);
    }
}
