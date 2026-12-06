package bo.aportaya.cumplimiento.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * MKT Ola 2 (CU-143): la matriz de acceso de {@link CribadosController} mientras sus rutas son transitorias (501). Fija lo que el
 * lote L3 no puede romper al implementarlas: sin sesion 401, sin el permiso (o con el del otro lado: portal contra
 * operador, persona contra servicio) 403, y con el permiso correcto la ruta existe. El lote reemplaza cada 501 por la
 * matriz completa de su caso de uso (BOLA por socio, roles ADMIN/VENTAS/ATENCION, idempotencia, errores del contrato).
 */
@PruebaWeb(CribadosController.class)
class CribadosControllerWebTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("sin sesion: cribar responde 401")
    void caso01() throws Exception {
        mvc.perform(
                        post("/cribados")
                                .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000001")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"tipoContraparte\":\"PERSONA_JURIDICA\",\"referenciaId\":\"00000000-0000-4000-8000-0000000000aa\",\"razonSocial\":\"Socio sintetico SRL\",\"nit\":\"1234567\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("una persona no pide cribados: 403")
    void caso02() throws Exception {
        mvc.perform(post("/cribados")
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                "{\"tipoContraparte\":\"PERSONA_JURIDICA\",\"referenciaId\":\"00000000-0000-4000-8000-0000000000aa\",\"razonSocial\":\"Socio sintetico SRL\",\"nit\":\"1234567\"}")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("SERVICIO_PUBLICIDAD: cribar existe (501 transitorio)")
    void caso03() throws Exception {
        mvc.perform(post("/cribados")
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                "{\"tipoContraparte\":\"PERSONA_JURIDICA\",\"referenciaId\":\"00000000-0000-4000-8000-0000000000aa\",\"razonSocial\":\"Socio sintetico SRL\",\"nit\":\"1234567\"}")
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isNotImplemented());
    }

    @Test
    @DisplayName("BFLA: SERVICIO_PUBLICIDAD no resuelve coincidencias")
    void caso04() throws Exception {
        mvc.perform(post("/cribados/00000000-0000-4000-8000-0000000000aa/resolucion")
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"DESCARTADA\",\"fundamento\":\"homonimo sin relacion\"}")
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("oficial de cumplimiento: resolver existe (501)")
    void caso05() throws Exception {
        mvc.perform(post("/cribados/00000000-0000-4000-8000-0000000000aa/resolucion")
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"DESCARTADA\",\"fundamento\":\"homonimo sin relacion\"}")
                        .with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isNotImplemented());
    }
}
