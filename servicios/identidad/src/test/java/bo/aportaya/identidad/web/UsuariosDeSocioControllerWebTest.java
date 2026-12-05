package bo.aportaya.identidad.web;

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
 * MKT Ola 2 (CU-145): la matriz de acceso de {@link UsuariosDeSocioController} mientras sus rutas son transitorias (501). Fija lo que el
 * lote L3 no puede romper al implementarlas: sin sesion 401, sin el permiso (o con el del otro lado: portal contra
 * operador, persona contra servicio) 403, y con el permiso correcto la ruta existe. El lote reemplaza cada 501 por la
 * matriz completa de su caso de uso (BOLA por socio, roles ADMIN/VENTAS/ATENCION, idempotencia, errores del contrato).
 */
@PruebaWeb(UsuariosDeSocioController.class)
class UsuariosDeSocioControllerWebTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("sin sesion: invitar usuario de socio responde 401")
    void caso01() throws Exception {
        mvc.perform(
                        post("/usuarios-de-socio/invitaciones")
                                .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000001")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"correo\":\"a@ejemplo.invalid\",\"nombre\":\"Ana\",\"socioComercialId\":\"00000000-0000-4000-8000-0000000000aa\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("una persona (aunque sea ANUNCIANTE) no invita por la via de servicio: 403")
    void caso02() throws Exception {
        mvc.perform(post("/usuarios-de-socio/invitaciones")
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                "{\"correo\":\"a@ejemplo.invalid\",\"nombre\":\"Ana\",\"socioComercialId\":\"00000000-0000-4000-8000-0000000000aa\"}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("SERVICIO_PUBLICIDAD: invitar existe (501 transitorio)")
    void caso03() throws Exception {
        mvc.perform(post("/usuarios-de-socio/invitaciones")
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                "{\"correo\":\"a@ejemplo.invalid\",\"nombre\":\"Ana\",\"socioComercialId\":\"00000000-0000-4000-8000-0000000000aa\"}")
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isNotImplemented());
    }
}
