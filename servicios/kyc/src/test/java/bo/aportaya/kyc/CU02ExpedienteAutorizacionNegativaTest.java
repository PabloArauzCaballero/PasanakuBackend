package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * H4.S3.M5 · las rutas del expediente de la persona ({@code /usuarios/{usuarioId}/...}: su token de alta o su sesion),
 * el cotejo de titularidad ({@code DATOS_SENSIBLES_LEER} o la cuenta de servicio de entregas) y el borrador del alta
 * (publico, lo protege el correo confirmado en identidad). El arnes y los dobles: {@link BaseDeAutorizacionNegativa}.
 */
class CU02ExpedienteAutorizacionNegativaTest extends BaseDeAutorizacionNegativa {

    private static final String FECHA = "{\"fechaExpiracionDocumento\":\"2030-01-15\"}";
    private static final String NUEVO_DOCUMENTO =
            "{\"tipo\":\"CI\",\"numero\":\"1234567\",\"lugarExpedicion\":\"SC\",\"fechaExpiracion\":\"2031-01-15\"}";

    private MockHttpServletRequestBuilder subirFoto(UUID deQuien) {
        return multipart("/usuarios/{id}/documentos", deQuien)
                .file(new MockMultipartFile(
                        "archivo", "anverso.jpg", "image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8}))
                .param("cara", "ANVERSO")
                .header("Idempotency-Key", UUID.randomUUID());
    }

    private MockHttpServletRequestBuilder conDocumento(MockHttpServletRequestBuilder peticion) {
        return peticion.contentType(MediaType.APPLICATION_JSON).content(NUEVO_DOCUMENTO);
    }

    @Test
    @DisplayName("expediente ajeno: sin token, con el token de alta de OTRA persona o su sesion, y con un rol del"
            + " backoffice, 403 (o 401 donde exige sesion); nada se escribe ni se lee")
    void expedienteAjeno() throws Exception {
        mvc.perform(subirFoto(titular)).andExpect(status().isForbidden());
        // La misma ruta, literal, para que la matriz negativa la vea: POST /usuarios/{usuarioId}/documentos.
        mvc.perform(multipart("/usuarios/{id}/documentos", titular)
                        .file(new MockMultipartFile("archivo", "anverso.jpg", "image/jpeg", new byte[] {(byte) 0xFF}))
                        .param("cara", "ANVERSO")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .header("Token-De-Alta", tokenDe(otro)))
                .andExpect(status().isForbidden());
        mvc.perform(subirFoto(titular).header("Token-De-Alta", tokenDe(otro))).andExpect(status().isForbidden());
        mvc.perform(subirFoto(titular).with(participante(otro))).andExpect(status().isForbidden());
        mvc.perform(subirFoto(titular).with(operadorDe(operador))).andExpect(status().isForbidden());

        mvc.perform(get("/usuarios/{id}/verificacion", titular)).andExpect(status().isForbidden());
        mvc.perform(get("/usuarios/{id}/verificacion", titular).header("Token-De-Alta", tokenDe(otro)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/usuarios/{id}/verificacion", titular).with(participante(otro)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/usuarios/{id}/verificacion", titular).with(operadorDe(operador)))
                .andExpect(status().isForbidden());

        var fecha = put("/usuarios/{id}/documento/fecha-expiracion", titular);
        mvc.perform(fecha.contentType(MediaType.APPLICATION_JSON).content(FECHA))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/usuarios/{id}/documento/fecha-expiracion", titular)
                        .with(participante(otro))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(FECHA))
                .andExpect(status().isForbidden());

        mvc.perform(conDocumento(post("/usuarios/{id}/verificacion", titular))).andExpect(status().isUnauthorized());
        mvc.perform(conDocumento(post("/usuarios/{id}/verificacion", titular).with(participante(otro))))
                .andExpect(status().isForbidden());
        mvc.perform(conDocumento(post("/usuarios/{id}/verificacion", titular).with(Sesiones.sinPermisos())))
                .andExpect(status().isForbidden());

        assertThat(lecturasDe(titular)).isEmpty();
        assertThat(dsl.fetchValue(
                        "SELECT fecha_expiracion::text FROM kyc.documento_identidad WHERE usuario_id = ?", titular))
                .isEqualTo("2031-01-15");
        assertThat(dsl.fetchCount(
                        DSL.table(DSL.name("kyc", "verificacion_kyc")),
                        DSL.field("usuario_id").eq(titular)))
                .isEqualTo(1);
        Mockito.verifyNoInteractions(almacen);
    }

    @Test
    @DisplayName("expediente propio: la persona lee su estado con su token de alta y la lectura queda a su nombre")
    void estadoPropioQuedaRegistrado() throws Exception {
        mvc.perform(get("/usuarios/{id}/verificacion", titular).header("Token-De-Alta", tokenDe(titular)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_REVISION"));
        assertThat(lecturasDe(titular)).containsExactly(titular + "|DOCUMENTO_IDENTIDAD|LECTURA|" + IP);
    }

    @Test
    @DisplayName(
            "expediente propio: la persona corrige la fecha de vencimiento de SU documento con el rol real (ADR-093)")
    void fechaPropiaSeGuarda() throws Exception {
        mvc.perform(put("/usuarios/{id}/documento/fecha-expiracion", titular)
                        .with(participante(titular))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(FECHA))
                .andExpect(status().isNoContent());
        assertThat(dsl.fetchValue(
                        "SELECT fecha_expiracion::text FROM kyc.documento_identidad WHERE usuario_id = ?", titular))
                .isEqualTo("2030-01-15");
    }

    private MockHttpServletRequestBuilder titularidad() {
        return post("/usuarios/{id}/titularidad/verificacion", titular)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombreCompleto\":\"Ana Quispe\",\"documento\":\"" + documento + "\"}");
    }

    @Test
    @DisplayName("titularidad: sin token 401; el propio titular, otra persona y el operador sin el permiso, 403")
    void titularidadNiega() throws Exception {
        mvc.perform(titularidad()).andExpect(status().isUnauthorized());
        mvc.perform(titularidad().with(participante(titular))).andExpect(status().isForbidden());
        mvc.perform(titularidad().with(participante(otro))).andExpect(status().isForbidden());
        mvc.perform(titularidad().with(operadorDe(operador))).andExpect(status().isForbidden());
        mvc.perform(titularidad().with(Sesiones.de(servicioEntregas, "BACKOFFICE", "SERVICIO_IDENTIDAD")))
                .andExpect(status().isForbidden());
        assertThat(lecturasDe(titular)).isEmpty();
    }

    @Test
    @DisplayName("titularidad: entregas pregunta, la respuesta es solo si/no y la lectura queda a nombre de su cuenta")
    void titularidadRegistraLaLectura() throws Exception {
        // F1.L4.M18: el documento recien subido esta EN_REVISION y no se coteja; tras la revision (APROBADA) si.
        mvc.perform(titularidad().with(servicioDeEntregas(servicioEntregas)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coincide").value(false));
        dsl.execute("UPDATE kyc.documento_identidad SET estado = 'APROBADA' WHERE usuario_id = ?", titular);
        mvc.perform(titularidad().with(servicioDeEntregas(servicioEntregas)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coincide").value(true))
                .andExpect(jsonPath("$.documento").doesNotExist());
        assertThat(lecturasDe(titular)).containsExactly(servicioEntregas + "|DOCUMENTO_IDENTIDAD|LECTURA|" + IP);
    }

    @Test
    @DisplayName("borrador: con la verificacion de correo de OTRA persona, 422 AP-CU01-09 y no se escribe nada")
    void borradorDeOtroCorreo() throws Exception {
        UUID ajena = IDENTIDAD.confirmado("otra@example.test");
        long antes = dsl.fetchCount(DSL.table(DSL.name("kyc", "borrador_onboarding")));
        mvc.perform(put("/usuarios/verificaciones/correo/{v}/borrador", ajena)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"ana@example.test\",\"nombres\":\"Ana\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU01-09"));
        assertThat(dsl.fetchCount(DSL.table(DSL.name("kyc", "borrador_onboarding"))))
                .isEqualTo(antes);
    }
}
