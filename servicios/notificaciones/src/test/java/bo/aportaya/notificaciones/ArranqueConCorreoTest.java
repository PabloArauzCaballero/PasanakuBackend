package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria;
import bo.aportaya.notificaciones.infraestructura.correo.EnrutadorDeCorreo;
import bo.aportaya.notificaciones.trabajos.DespachoDeLaCola;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * L4 · the e-mail switch and the dispatcher switch in the REAL startup of the context (rule 90.3.4), with the same
 * variable names the Coolify compose passes. Gmail is never contacted: the client only talks to Google when CU-83
 * sends something, and here nothing is queued.
 */
class ArranqueConCorreoTest {

    private static ConfigurableApplicationContext arrancar(String... extra) {
        var contenedor = BaseDePrueba.contenedor();
        List<String> propiedades = new ArrayList<>(List.of(
                "spring.datasource.url=" + contenedor.getJdbcUrl(),
                "spring.datasource.username=" + contenedor.getUsername(),
                "spring.datasource.password=" + contenedor.getPassword(),
                "spring.kafka.bootstrap-servers=localhost:9092",
                "aportaya.jwt.jwks-uri=http://identidad:8080/.well-known/jwks.json",
                "SEGURIDAD_PIMIENTA=pimienta-de-prueba",
                "WEBHOOK_SECRETO=secreto-de-prueba-solo-para-pruebas",
                "spring.application.name=notificaciones-arranque-correo",
                "server.port=0"));
        propiedades.addAll(List.of(extra));
        return new SpringApplicationBuilder(Aplicacion.class)
                .web(WebApplicationType.SERVLET)
                .run(propiedades.stream().map(p -> "--" + p).toArray(String[]::new));
    }

    private static final String[] CREDENCIALES = {
        "GMAIL_CLIENT_ID=cliente-sintetico",
        "GMAIL_CLIENT_SECRET=secreto-sintetico",
        "GMAIL_REFRESH_TOKEN=refresco-sintetico",
        "GMAIL_FROM_EMAIL=avisos@aportaya.example"
    };

    @Test
    @DisplayName("Por omision (sin variables) arranca con el correo SIMULADO y SIN el despachador de la cola")
    void porOmision() {
        try (var ctx = arrancar()) {
            assertThat(ctx.getBean(AdaptadorMensajeria.class)).isNotNull();
            assertThat(ctx.getBean(EnrutadorDeCorreo.class)).isNotNull();
            assertThat(ctx.getBeansOfType(DespachoDeLaCola.class)).isEmpty();
        }
    }

    @Test
    @DisplayName("NOTIFICACIONES_DESPACHO_HABILITADO=true enciende el despachador de CU-83")
    void despachoEncendidoPorVariable() {
        try (var ctx = arrancar("NOTIFICACIONES_DESPACHO_HABILITADO=true")) {
            assertThat(ctx.getBeansOfType(DespachoDeLaCola.class)).hasSize(1);
        }
    }

    @Test
    @DisplayName("NOTIFICACIONES_CORREO_PROVEEDOR=gmail_api con las cuatro credenciales arranca")
    void gmailConCredencialesArranca() {
        List<String> todo = new ArrayList<>(List.of(CREDENCIALES));
        todo.add("NOTIFICACIONES_CORREO_PROVEEDOR=gmail_api");
        try (var ctx = arrancar(todo.toArray(String[]::new))) {
            assertThat(ctx.getBean(EnrutadorDeCorreo.class)).isNotNull();
        }
    }

    @Test
    @DisplayName("gmail_api sin GMAIL_REFRESH_TOKEN NO arranca, nombra la variable y no muestra ningun valor")
    void gmailSinUnaCredencialNoArranca() {
        assertThatThrownBy(() -> arrancar(
                        "NOTIFICACIONES_CORREO_PROVEEDOR=gmail_api",
                        "GMAIL_CLIENT_ID=cliente-sintetico",
                        "GMAIL_CLIENT_SECRET=secreto-sintetico",
                        "GMAIL_FROM_EMAIL=avisos@aportaya.example"))
                .hasStackTraceContaining("GMAIL_REFRESH_TOKEN es obligatoria")
                .satisfies(e -> assertThat(mensajesDelFallo(e)).doesNotContain("secreto-sintetico"));
    }

    @Test
    @DisplayName("gmail_api con GMAIL_FROM_EMAIL que no es una direccion NO arranca")
    void remitenteInvalidoNoArranca() {
        assertThatThrownBy(() -> arrancar(
                        "NOTIFICACIONES_CORREO_PROVEEDOR=gmail_api",
                        "GMAIL_CLIENT_ID=c",
                        "GMAIL_CLIENT_SECRET=s",
                        "GMAIL_REFRESH_TOKEN=r",
                        "GMAIL_FROM_EMAIL=avisos\r\nBcc: x@y.z"))
                .hasStackTraceContaining("GMAIL_FROM_EMAIL no es una direccion de correo valida");
    }

    @Test
    @DisplayName("Un proveedor de correo desconocido (errata) NO arranca: no cae en silencio al simulador")
    void proveedorDesconocidoNoArranca() {
        assertThatThrownBy(() -> arrancar("NOTIFICACIONES_CORREO_PROVEEDOR=gmail"))
                .hasStackTraceContaining("NOTIFICACIONES_CORREO_PROVEEDOR");
    }

    private static String mensajesDelFallo(Throwable e) {
        return java.util.stream.Stream.iterate(e, java.util.Objects::nonNull, Throwable::getCause)
                .map(Throwable::toString)
                .collect(java.util.stream.Collectors.joining("\n"));
    }
}
