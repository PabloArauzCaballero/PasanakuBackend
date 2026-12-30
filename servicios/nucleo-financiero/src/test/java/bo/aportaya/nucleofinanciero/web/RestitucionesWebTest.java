package bo.aportaya.nucleofinanciero.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado;
import bo.aportaya.nucleofinanciero.aplicacion.CU245CerrarRestitucion;
import bo.aportaya.nucleofinanciero.aplicacion.CierreDiarioDesdeContabilidad;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRestituciones;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarTesoreria;
import bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ReclamosDeRestitucion;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-245 · quien no es de Tesoreria no llega a preguntar ni a decidir. Contra la base: {@code CU245*Test}. */
@PruebaWeb(ContabilidadController.class)
@MockitoBean(
        types = {ConsultarTesoreria.class, CierreDiarioDesdeContabilidad.class, CU13LiberarRetencionDelMercado.class})
class RestitucionesWebTest {

    private static final String ID = "eeeeeeee-0000-4000-8000-000000000245";
    private static final String ACTO =
            """
            {"tipo":"ASUMIDA","importe":{"monto":"10.00","moneda":"BOB"},"motivo":"La empresa asume lo que falta","comprobante":"acta 1"}""";
    private static final String MOTIVO = "{\"motivo\":\"Se cargo el recibo equivocado\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU245CerrarRestitucion cerrar;

    @MockitoBean
    private ConsultarRestituciones consulta;

    @MockitoBean
    private InteresEnLaBilletera interes;

    @MockitoBean
    private ReclamosDeRestitucion reclamos;

    @Test
    @DisplayName("reclamos · sin sesion 401; sin RESTITUCION_AUTORIZAR no se ven ni se resuelven")
    void reclamos() throws Exception {
        String lista = "/contabilidad/restituciones/{reversoId}/reclamos";
        String resolucion = "/contabilidad/restituciones/reclamos/{avisoId}/resolucion";
        String decision = "{\"aceptado\":true,\"motivo\":\"Se cargo el recibo equivocado\"}";
        mvc.perform(get(lista, ID)).andExpect(status().isUnauthorized());
        mvc.perform(con(post(resolucion, ID), decision)).andExpect(status().isUnauthorized());
        for (String permiso : new String[] {"TESORERIA_OPERAR", "CONTABILIDAD_LIBRO_LEER", "BILLETERA_VER"}) {
            var sesion = Sesiones.como("BACKOFFICE", permiso);
            mvc.perform(get(lista, ID).with(sesion)).andExpect(status().isForbidden());
            mvc.perform(con(post(resolucion, ID), decision).with(sesion)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(reclamos, interes);
    }

    private static MockHttpServletRequestBuilder con(MockHttpServletRequestBuilder ruta, String cuerpo) {
        return ruta.header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName("listar · sin sesion 401; una persona, un socio y quien solo lee la bitacora 403; nadie lee")
    void listar() throws Exception {
        mvc.perform(get("/contabilidad/restituciones")).andExpect(status().isUnauthorized());
        for (String permiso : new String[] {"BILLETERA_VER", "PORTAL_SOCIO", "AUDITORIA_LEER", "REVERSO_AUTORIZAR"}) {
            mvc.perform(get("/contabilidad/restituciones").with(Sesiones.como("BACKOFFICE", permiso)))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(cerrar, consulta, interes);
    }

    @Test
    @DisplayName(
            "pedir, autorizar y rechazar · sin sesion 401; sin TESORERIA_OPERAR 403, aunque lea el libro o autorice reversos")
    void decidir() throws Exception {
        mvc.perform(con(post("/contabilidad/restituciones/{reversoId}/actos", ID), ACTO))
                .andExpect(status().isUnauthorized());
        mvc.perform(con(post("/contabilidad/restituciones/actos/{actoId}/autorizacion", ID), "{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(con(post("/contabilidad/restituciones/actos/{actoId}/rechazo", ID), MOTIVO))
                .andExpect(status().isUnauthorized());
        for (String permiso :
                new String[] {"BILLETERA_OPERAR", "CONTABILIDAD_LIBRO_LEER", "REVERSO_AUTORIZAR", "AUDITORIA_LEER"}) {
            var sesion = Sesiones.como("BACKOFFICE", permiso);
            mvc.perform(con(post("/contabilidad/restituciones/{reversoId}/actos", ID), ACTO)
                            .with(sesion))
                    .andExpect(status().isForbidden());
            mvc.perform(con(post("/contabilidad/restituciones/actos/{actoId}/autorizacion", ID), "{}")
                            .with(sesion))
                    .andExpect(status().isForbidden());
            mvc.perform(con(post("/contabilidad/restituciones/actos/{actoId}/rechazo", ID), MOTIVO)
                            .with(sesion))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(cerrar, consulta, interes);
    }

    @Test
    @DisplayName("autorizar · quien pide desde Tesoreria no aprueba: 403 sin RESTITUCION_AUTORIZAR, y nada se consulta")
    void tesoreriaNoAprueba() throws Exception {
        mvc.perform(con(post("/contabilidad/restituciones/actos/{actoId}/autorizacion", ID), "{}")
                        .with(Sesiones.como("BACKOFFICE", "TESORERIA_OPERAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cerrar, consulta, interes);
    }

    @Test
    @DisplayName("pedir · quien solo aprueba no pide un pago: 403 sin TESORERIA_OPERAR")
    void contabilidadNoPide() throws Exception {
        mvc.perform(con(post("/contabilidad/restituciones/{reversoId}/actos", ID), ACTO.replace("ASUMIDA", "PAGO"))
                        .with(Sesiones.como("BACKOFFICE", "RESTITUCION_AUTORIZAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cerrar, consulta, interes);
    }

    @Test
    @DisplayName("pedir · un campo que el contrato no declara es 400: nadie manda quien autoriza ni con que cuenta")
    void campoDeMas() throws Exception {
        mvc.perform(con(
                                post("/contabilidad/restituciones/{reversoId}/actos", ID),
                                ACTO.replace("{\"tipo\"", "{\"autorizadoPor\":\"" + ID + "\",\"tipo\""))
                        .with(Sesiones.como("BACKOFFICE", "TESORERIA_OPERAR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cerrar);
    }
}
