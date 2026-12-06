package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.infraestructura.ConfiguracionDeCircuito;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Desenlace;
import bo.aportaya.publicidad.socios.infraestructura.AccesosDeIdentidadPorHttp;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S3.M4 · el adaptador hacia identidad ({@code invitarUsuarioDeSocio}, {@code revocarAccesoDeSocio}) contra un
 * servidor HTTP de verdad (doble declarado), en sus tres niveles: correcto (201 con el usuario, la misma clave, el correo
 * en el cuerpo y no en la URL), limite (revocar un usuario que ya no existe = hecho) e invalido (422 con su codigo, 5xx,
 * sin credencial, cuerpo sin usuario y sin respuesta dentro del timeout).
 */
class AccesosDeIdentidadPorHttpTest {

    static final UUID USUARIO = UUID.fromString("5a000000-0000-4000-8000-0000000000a9");
    static final UUID SOCIO = UUID.fromString("5a000000-0000-4000-8000-0000000000aa");
    static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-publicidad");

    static AccesosDeIdentidadPorHttp contra(ServidorHttpDePrueba s, CredencialDeServicio c) {
        return new AccesosDeIdentidadPorHttp(
                ServidorHttpDePrueba.cliente(), s.url(), ConfiguracionDeCircuito.porOmision(), c);
    }

    @Test
    @DisplayName("correcto: invitar devuelve el usuario y manda la misma clave; el correo va en el cuerpo")
    void invitar() throws Exception {
        try (var s = new ServidorHttpDePrueba(
                201, "{\"usuarioId\":\"" + USUARIO + "\",\"yaExistia\":false,\"invitacionEnviada\":true}", 0)) {
            var i = contra(s, SERVICIO).invitar("p@ejemplo.bo", "Persona Prueba", SOCIO, "k-1");
            assertThat(i.desenlace()).isEqualTo(Desenlace.HECHO);
            assertThat(i.usuarioId()).isEqualTo(USUARIO);
            assertThat(s.clave.get()).isEqualTo("k-1");
            assertThat(s.ruta.get())
                    .isEqualTo("/usuarios-de-socio/invitaciones")
                    .doesNotContain("ejemplo");
            assertThat(s.cuerpoRecibido.get()).contains("p@ejemplo.bo").contains(SOCIO.toString());
            assertThat(s.autorizacion.get()).isEqualTo("Bearer token-de-servicio-publicidad");
        }
    }

    @Test
    @DisplayName("límite: revocar responde 204 o 404 (ya no existe) y los dos cuentan como hecho")
    void revocar() throws Exception {
        try (var s = new ServidorHttpDePrueba(204, "", 0)) {
            assertThat(contra(s, SERVICIO).revocar(USUARIO, "k")).isTrue();
            assertThat(s.ruta.get()).isEqualTo("/usuarios-de-socio/" + USUARIO + "/revocacion");
        }
        try (var s = new ServidorHttpDePrueba(404, "", 0)) {
            assertThat(contra(s, SERVICIO).revocar(USUARIO, "k")).isTrue();
        }
    }

    @Test
    @DisplayName(
            "inválido: 422 con su código es rechazo; 500, sin credencial, sin usuario o sin respuesta a tiempo → NO_DISPONIBLE")
    void invalidos() throws Exception {
        try (var s = new ServidorHttpDePrueba(422, "{\"codigo\":\"AP-CU145-07\",\"mensaje\":\"x\"}", 0)) {
            var i = contra(s, SERVICIO).invitar("p@ejemplo.bo", "Persona", SOCIO, "k");
            assertThat(i.desenlace()).isEqualTo(Desenlace.RECHAZADO);
            assertThat(i.codigo()).isEqualTo("AP-CU145-07");
        }
        try (var s = new ServidorHttpDePrueba(500, "{}", 0)) {
            assertThat(contra(s, SERVICIO)
                            .invitar("p@ejemplo.bo", "Persona", SOCIO, "k")
                            .desenlace())
                    .isEqualTo(Desenlace.NO_DISPONIBLE);
            assertThat(contra(s, SERVICIO).revocar(USUARIO, "k")).isFalse();
        }
        try (var s = new ServidorHttpDePrueba(201, "{\"yaExistia\":true}", 0)) {
            assertThat(contra(s, SERVICIO)
                            .invitar("p@ejemplo.bo", "Persona", SOCIO, "k")
                            .desenlace())
                    .isEqualTo(Desenlace.NO_DISPONIBLE);
            assertThat(contra(s, CredencialDeServicio.ninguna())
                            .invitar("p@ejemplo.bo", "Persona", SOCIO, "k")
                            .desenlace())
                    .isEqualTo(Desenlace.NO_DISPONIBLE);
        }
        try (var s = new ServidorHttpDePrueba(201, "{\"usuarioId\":\"" + USUARIO + "\"}", 1500)) {
            assertThat(contra(s, SERVICIO)
                            .invitar("p@ejemplo.bo", "Persona", SOCIO, "k")
                            .desenlace())
                    .isEqualTo(Desenlace.NO_DISPONIBLE);
        }
    }
}
