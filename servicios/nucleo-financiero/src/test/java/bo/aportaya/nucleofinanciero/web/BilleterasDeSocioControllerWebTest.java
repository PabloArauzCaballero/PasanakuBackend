package bo.aportaya.nucleofinanciero.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
 * MKT Ola 2 (CU-148 y CU-149): la matriz de acceso de {@link BilleterasDeSocioController} mientras sus rutas son transitorias (501). Fija lo que el
 * lote L2 no puede romper al implementarlas: sin sesion 401, sin el permiso (o con el del otro lado: portal contra
 * operador, persona contra servicio) 403, y con el permiso correcto la ruta existe. El lote reemplaza cada 501 por la
 * matriz completa de su caso de uso (BOLA por socio, roles ADMIN/VENTAS/ATENCION, idempotencia, errores del contrato).
 */
@PruebaWeb(BilleterasDeSocioController.class)
class BilleterasDeSocioControllerWebTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("sin sesion: la billetera del socio responde 401")
    void caso01() throws Exception {
        mvc.perform(get("/billeteras-de-socio/00000000-0000-4000-8000-0000000000aa"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("participante sin PORTAL_SOCIO: 403")
    void caso02() throws Exception {
        mvc.perform(get("/billeteras-de-socio/00000000-0000-4000-8000-0000000000aa")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("PORTAL_SOCIO: la billetera existe (501 transitorio)")
    void caso03() throws Exception {
        mvc.perform(get("/billeteras-de-socio/00000000-0000-4000-8000-0000000000aa")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isNotImplemented());
    }

    @Test
    @DisplayName("BFLA: el usuario del portal no verifica la cuenta del negocio")
    void caso04() throws Exception {
        mvc.perform(post("/billeteras-de-socio/00000000-0000-4000-8000-0000000000aa/cuenta-bancaria/verificacion")
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"VERIFICAR\"}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("operador: verificar la cuenta del negocio existe (501)")
    void caso05() throws Exception {
        mvc.perform(post("/billeteras-de-socio/00000000-0000-4000-8000-0000000000aa/cuenta-bancaria/verificacion")
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"VERIFICAR\"}")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isNotImplemented());
    }

    @Test
    @DisplayName("BFLA: el operador no retira por el socio")
    void caso06() throws Exception {
        mvc.perform(get("/billeteras-de-socio/00000000-0000-4000-8000-0000000000aa/retiros")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("permiso alternativo: SERVICIO_PUBLICIDAD consulta la cuenta del negocio (501)")
    void caso07() throws Exception {
        mvc.perform(get("/billeteras-de-socio/00000000-0000-4000-8000-0000000000aa/cuenta-bancaria")
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isNotImplemented());
    }
}
