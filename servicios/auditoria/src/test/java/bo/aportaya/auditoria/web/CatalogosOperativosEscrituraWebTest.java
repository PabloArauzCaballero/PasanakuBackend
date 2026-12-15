package bo.aportaya.auditoria.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.auditoria.aplicacion.GestionarCatalogosOperativos;
import bo.aportaya.auditoria.dominio.CamposDeElementoCatalogo;
import bo.aportaya.auditoria.web.generado.modelo.ElementoCatalogoOperativo;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** L12 · Create, edit and logical delete of catalog elements: contract, authorization matrix and error mapping. */
@PruebaWeb(AuditoriaController.class)
class CatalogosOperativosEscrituraWebTest {

    private static final String BASE = "/auditoria/catalogos/HECHOS_GENERADORES/elementos";
    private static final String CREAR =
            """
            {"codigo":"NUEVO_HECHO","nombre":"Nuevo hecho","descripcion":"Prueba sintetica","orden":5,"motivo":"Alta pedida"}
            """;
    private static final String EDITAR =
            """
            {"nombre":"Renombrado","descripcion":"Otra","orden":2,"version":3,"motivo":"Correccion de nombre"}
            """;
    private static final String BAJA = """
            {"motivo":"Ya no se usa"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private GestionarCatalogosOperativos casoDeUso;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.ConsultarBitacora bitacoraCasoDeUso;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU07EjercerDerechos cu07;

    private static ElementoCatalogoOperativo elemento(String id, int version) {
        ElementoCatalogoOperativo e = new ElementoCatalogoOperativo();
        e.setId(id);
        e.setCatalogoCodigo("HECHOS_GENERADORES");
        e.setCodigo("NUEVO_HECHO");
        e.setNombre("Nuevo hecho");
        e.setDescripcion("Prueba sintetica");
        e.setActivo(true);
        e.setOrden(5);
        e.setActualizadoEn(OffsetDateTime.of(2026, 12, 12, 0, 0, 0, 0, ZoneOffset.UTC));
        e.setVersion(version);
        return e;
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder r, String cuerpo) {
        return r.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    @Test
    @DisplayName("201: POST crea el elemento con CATALOGO_EDITAR y activo por omision")
    void crear() throws Exception {
        when(casoDeUso.crear(
                        eq("HECHOS_GENERADORES"),
                        eq(new CamposDeElementoCatalogo("NUEVO_HECHO", "Nuevo hecho", "Prueba sintetica", 5, true)),
                        eq("Alta pedida"),
                        any()))
                .thenReturn(Optional.of(elemento("e-1", 0)));

        mvc.perform(json(post(BASE), CREAR).with(Sesiones.como("OPERADOR", "CATALOGO_EDITAR")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("e-1"))
                .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    @DisplayName("409: POST con codigo repetido devuelve el codigo de error y el campo")
    void crearRepetido() throws Exception {
        when(casoDeUso.crear(any(), any(), any(), any()))
                .thenThrow(new ConflictoDeEstado(
                        GestionarCatalogosOperativos.CODIGO_REPETIDO,
                        "Ese código ya existe",
                        java.util.Map.of("campo", "codigo")));

        mvc.perform(json(post(BASE), CREAR).with(Sesiones.como("OPERADOR", "CATALOGO_EDITAR")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU130-11"));
    }

    @Test
    @DisplayName("400: POST con codigo en minusculas o motivo corto no llega al caso de uso")
    void crearInvalido() throws Exception {
        mvc.perform(json(post(BASE), CREAR.replace("NUEVO_HECHO", "nuevo hecho"))
                        .with(Sesiones.como("OPERADOR", "CATALOGO_EDITAR")))
                .andExpect(status().isBadRequest());
        mvc.perform(json(post(BASE), CREAR.replace("Alta pedida", "no"))
                        .with(Sesiones.como("OPERADOR", "CATALOGO_EDITAR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(casoDeUso);
    }

    @Test
    @DisplayName("404: POST a un catalogo inexistente")
    void crearEnCatalogoInexistente() throws Exception {
        when(casoDeUso.crear(any(), any(), any(), any())).thenReturn(Optional.empty());
        mvc.perform(json(post(BASE), CREAR).with(Sesiones.como("OPERADOR", "CATALOGO_EDITAR")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("200 y 409: PUT edita con la version leida; una version vieja es conflicto")
    void editar() throws Exception {
        when(casoDeUso.editar(eq("HECHOS_GENERADORES"), eq("e-1"), any(), eq(3), eq("Correccion de nombre"), any()))
                .thenReturn(Optional.of(elemento("e-1", 4)));
        mvc.perform(json(put(BASE + "/e-1"), EDITAR).with(Sesiones.como("OPERADOR", "CATALOGO_EDITAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(4));

        when(casoDeUso.editar(any(), eq("e-2"), any(), anyInt(), any(), any()))
                .thenThrow(new ConflictoDeEstado(GestionarCatalogosOperativos.VERSION_VIEJA, "Otra persona"));
        mvc.perform(json(put(BASE + "/e-2"), EDITAR).with(Sesiones.como("OPERADOR", "CATALOGO_EDITAR")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU130-12"));
    }

    @Test
    @DisplayName("200 y 409: la baja logica responde el elemento; repetirla es conflicto")
    void baja() throws Exception {
        when(casoDeUso.darDeBaja(eq("HECHOS_GENERADORES"), eq("e-1"), eq("Ya no se usa"), any()))
                .thenReturn(Optional.of(elemento("e-1", 1)));
        mvc.perform(json(post(BASE + "/e-1/baja"), BAJA).with(Sesiones.como("OPERADOR", "CATALOGO_EDITAR")))
                .andExpect(status().isOk());

        when(casoDeUso.darDeBaja(any(), eq("e-2"), any(), any()))
                .thenThrow(new ConflictoDeEstado(GestionarCatalogosOperativos.DADO_DE_BAJA, "Ya dado de baja"));
        mvc.perform(json(post(BASE + "/e-2/baja"), BAJA).with(Sesiones.como("OPERADOR", "CATALOGO_EDITAR")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU130-13"));
    }

    @Test
    @DisplayName("401 y 403: sin sesion o solo con lectura no se escribe nada")
    void matrizNegativa() throws Exception {
        mvc.perform(json(post(BASE), CREAR)).andExpect(status().isUnauthorized());
        mvc.perform(json(put(BASE + "/e-1"), EDITAR)).andExpect(status().isUnauthorized());
        mvc.perform(json(post(BASE + "/e-1/baja"), BAJA)).andExpect(status().isUnauthorized());

        var lector = Sesiones.como("AUDITOR", "AUDITORIA_LEER");
        mvc.perform(json(post(BASE), CREAR).with(lector)).andExpect(status().isForbidden());
        mvc.perform(json(put(BASE + "/e-1"), EDITAR).with(lector)).andExpect(status().isForbidden());
        mvc.perform(json(post(BASE + "/e-1/baja"), BAJA).with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(casoDeUso);
    }
}
