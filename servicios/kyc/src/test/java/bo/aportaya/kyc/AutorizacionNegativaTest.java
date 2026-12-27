package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * H4.S3.M5 · el portal de riesgo ({@code VERIFICACION_RESOLVER}) y las rutas internas para identidad
 * ({@code SERVICIO_IDENTIDAD}): quien no tiene el permiso no lee ni escribe nada, y quien lo tiene deja una fila en la
 * bitacora de lectura por cada lectura del expediente. El arnes y los dobles: {@link BaseDeAutorizacionNegativa}. Las
 * rutas del expediente de la persona y el cotejo de titularidad: {@link CU02ExpedienteAutorizacionNegativaTest}.
 */
class AutorizacionNegativaTest extends BaseDeAutorizacionNegativa {

    private static final String HASH = "a".repeat(64);
    private static final String DOCUMENTO_DEL_ALTA = "{\"tipo\":\"CI\",\"hashNumero\":\"" + HASH
            + "\",\"numeroCifrado\":\"cifrado:" + HASH + "\",\"paisEmision\":\"BO\",\"lugarExpedicion\":\"LP\","
            + "\"fechaExpiracion\":\"2031-01-15\"}";

    private String estadoDelExpediente() {
        return dsl.fetchValue("SELECT estado FROM kyc.verificacion_kyc WHERE id = ?", verificacion)
                .toString();
    }

    private MockHttpServletRequestBuilder[] rutasDelPortal() {
        return new MockHttpServletRequestBuilder[] {
            get("/identidad/verificaciones").param("estado", "EN_REVISION"),
            get("/identidad/verificaciones/{v}/fotos/{cara}", verificacion, "ANVERSO")
                    .param("motivo", "REVISION_DEL_ALTA"),
            get("/identidad/verificaciones/{v}/fotos/{cara}/contenido", verificacion, "ANVERSO")
                    .param("motivo", "REVISION_DEL_ALTA"),
            post("/identidad/verificaciones/{v}/decision", verificacion)
                    .header("Idempotency-Key", UUID.randomUUID())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"decision\":\"APROBAR\"}")
        };
    }

    @Test
    @DisplayName("portal de riesgo: sin token 401; participante (incluso el titular) y otra persona 403; nada se lee")
    void portalDeRiesgoNiegaYNoDejaLectura() throws Exception {
        for (var ruta : rutasDelPortal()) {
            mvc.perform(ruta).andExpect(status().isUnauthorized());
        }
        for (RequestPostProcessor sesion : new RequestPostProcessor[] {
            participante(titular), participante(otro), Sesiones.de(otro, "BACKOFFICE", "DATOS_SENSIBLES_LEER")
        }) {
            for (var ruta : rutasDelPortal()) {
                mvc.perform(ruta.with(sesion)).andExpect(status().isForbidden());
            }
        }
        assertThat(lecturasDe(titular)).isEmpty();
        assertThat(estadoDelExpediente()).isEqualTo("EN_REVISION");
    }

    @Test
    @DisplayName(
            "portal de riesgo: el operador con permiso lee y CADA lectura deja su fila (cola, foto, bytes, decision)")
    void portalDeRiesgoRegistraCadaLectura() throws Exception {
        mvc.perform(get("/identidad/verificaciones")
                        .param("estado", "EN_REVISION")
                        .with(operadorDe(operador)))
                .andExpect(status().isOk());
        mvc.perform(get("/identidad/verificaciones/{v}/fotos/{cara}", verificacion, "ANVERSO")
                        .param("motivo", "REVISION_DEL_ALTA")
                        .with(operadorDe(operador)))
                .andExpect(status().isOk());
        mvc.perform(get("/identidad/verificaciones/{v}/fotos/{cara}/contenido", verificacion, "SELFIE")
                        .param("motivo", "REVISION_DEL_ALTA")
                        .with(operadorDe(operador)))
                .andExpect(status().isOk());
        mvc.perform(post("/identidad/verificaciones/{v}/decision", verificacion)
                        .with(operadorDe(operador))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APROBAR\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("APROBADA"));

        String quien = operador + "|DOCUMENTO_IDENTIDAD|";
        assertThat(lecturasDe(titular))
                .containsExactly(
                        quien + "BUSQUEDA|" + IP,
                        quien + "LECTURA|" + IP,
                        quien + "LECTURA|" + IP,
                        quien + "LECTURA|" + IP);
        assertThat(lecturasDe(otro)).isEmpty();
    }

    @Test
    @DisplayName("portal de riesgo: una foto de un expediente que no existe no deja rastro de nadie")
    void fotoInexistenteNoDejaRastro() throws Exception {
        mvc.perform(get("/identidad/verificaciones/{v}/fotos/{cara}", UUID.randomUUID(), "ANVERSO")
                        .param("motivo", "REVISION_DEL_ALTA")
                        .with(operadorDe(operador)))
                .andExpect(status().is4xxClientError());
        assertThat(lecturasHechasPor(operador)).isZero();
    }

    private MockHttpServletRequestBuilder[] internas() {
        return new MockHttpServletRequestBuilder[] {
            post("/kyc/documentos/disponibilidad")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"hashNumero\":\"" + HASH + "\"}"),
            post("/kyc/altas/{id}/documento", otro)
                    .header("Idempotency-Key", UUID.randomUUID())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(DOCUMENTO_DEL_ALTA),
            post("/kyc/borradores/consulta")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"correo\":\"ana@example.test\"}"),
            post("/kyc/borradores/eliminacion")
                    .header("Idempotency-Key", UUID.randomUUID())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"correo\":\"ana@example.test\"}"),
            post("/kyc/verificaciones/aprobadas-vigentes")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"usuarioIds\":[\"" + titular + "\"]}"),
            post("/kyc/documentos/comparacion")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"usuarioId\":\"" + titular + "\",\"documentos\":[\"1234567\"]}")
        };
    }

    @Test
    @DisplayName("internas de identidad: sin token 401; participante, operador y OTRO servicio (entregas) 403")
    void internasSoloParaIdentidad() throws Exception {
        for (var ruta : internas()) {
            mvc.perform(ruta).andExpect(status().isUnauthorized());
        }
        for (RequestPostProcessor sesion : new RequestPostProcessor[] {
            participante(otro), operadorDe(operador), servicioDeEntregas(servicioEntregas)
        }) {
            for (var ruta : internas()) {
                mvc.perform(ruta.with(sesion)).andExpect(status().isForbidden());
            }
        }
        assertThat(dsl.fetchCount(
                        DSL.table(DSL.name("kyc", "documento_identidad")),
                        DSL.field("usuario_id").eq(otro)))
                .isZero();
    }
}
