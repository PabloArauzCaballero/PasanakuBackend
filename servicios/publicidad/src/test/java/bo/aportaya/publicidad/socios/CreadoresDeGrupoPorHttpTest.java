package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.infraestructura.ConfiguracionDeCircuito;
import bo.aportaya.publicidad.socios.dominio.CreadoresDeGrupo.Respuesta;
import bo.aportaya.publicidad.socios.infraestructura.CreadoresDeGrupoPorHttp;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * S2 (dec9 lote5) · el adaptador REAL {@link CreadoresDeGrupoPorHttp} contra un doble declarado de {@code grupos}
 * ({@link ServidorHttpDePrueba}, regla 65), en tres niveles: CORRECTO (true/false, con la identidad de servicio),
 * LIMITE (otra persona, tipo equivocado, campo ausente) e INVALIDO (403, 404, 500, sin credencial, respuesta lenta).
 * Solo un 200 entendible es respuesta; lo demas es SIN_RESPUESTA. Falta contra el {@code grupos} real (REPORTE).
 */
class CreadoresDeGrupoPorHttpTest {

    private static final UUID USUARIO = UUID.fromString("d9150000-0000-4000-8000-0000000000a1");
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-publicidad");

    private static CreadoresDeGrupoPorHttp creadores(ServidorHttpDePrueba s, CredencialDeServicio c) {
        return new CreadoresDeGrupoPorHttp(
                ServidorHttpDePrueba.cliente(), s.url(), ConfiguracionDeCircuito.porOmision(), c);
    }

    private static String cuerpo(UUID usuario, String creo) {
        return "{\"usuarioId\":\"" + usuario + "\",\"creoUnGrupo\":" + creo + "}";
    }

    @Test
    @DisplayName(
            "CORRECTO · creoUnGrupo true es CREO, false es NO_CREO, con la identidad de servicio y la ruta del contrato")
    void correcto() throws Exception {
        try (var s = new ServidorHttpDePrueba(200, cuerpo(USUARIO, "true"), 0)) {
            assertThat(creadores(s, SERVICIO).creoUnGrupo(USUARIO)).isEqualTo(Respuesta.CREO);
            assertThat(s.autorizacion.get()).isEqualTo("Bearer token-de-servicio-publicidad");
            assertThat(s.ruta.get()).isEqualTo("/grupos/creadores/" + USUARIO);
        }
        try (var s = new ServidorHttpDePrueba(200, cuerpo(USUARIO, "false"), 0)) {
            assertThat(creadores(s, SERVICIO).creoUnGrupo(USUARIO)).isEqualTo(Respuesta.NO_CREO);
        }
    }

    @Test
    @DisplayName("LIMITE · respuesta de OTRA persona, booleano como texto o campo ausente: SIN_RESPUESTA, nunca CREO")
    void limite() throws Exception {
        try (var s = new ServidorHttpDePrueba(200, cuerpo(UUID.randomUUID(), "true"), 0)) {
            assertThat(creadores(s, SERVICIO).creoUnGrupo(USUARIO)).isEqualTo(Respuesta.SIN_RESPUESTA);
        }
        try (var s = new ServidorHttpDePrueba(200, cuerpo(USUARIO, "\"true\""), 0)) {
            assertThat(creadores(s, SERVICIO).creoUnGrupo(USUARIO)).isEqualTo(Respuesta.SIN_RESPUESTA);
        }
        try (var s = new ServidorHttpDePrueba(200, "{\"usuarioId\":\"" + USUARIO + "\"}", 0)) {
            assertThat(creadores(s, SERVICIO).creoUnGrupo(USUARIO)).isEqualTo(Respuesta.SIN_RESPUESTA);
        }
    }

    @Test
    @DisplayName("INVALIDO · 403, 404, 500, sin credencial y respuesta lenta: SIN_RESPUESTA")
    void invalido() throws Exception {
        for (int estado : new int[] {403, 404, 500}) {
            try (var s = new ServidorHttpDePrueba(estado, "{}", 0)) {
                assertThat(creadores(s, SERVICIO).creoUnGrupo(USUARIO)).isEqualTo(Respuesta.SIN_RESPUESTA);
            }
        }
        try (var s = new ServidorHttpDePrueba(200, cuerpo(USUARIO, "true"), 0)) {
            assertThat(creadores(s, CredencialDeServicio.ninguna()).creoUnGrupo(USUARIO))
                    .isEqualTo(Respuesta.SIN_RESPUESTA);
        }
        try (var s = new ServidorHttpDePrueba(200, cuerpo(USUARIO, "true"), 2500)) {
            assertThat(creadores(s, SERVICIO).creoUnGrupo(USUARIO)).isEqualTo(Respuesta.SIN_RESPUESTA);
        }
    }
}
