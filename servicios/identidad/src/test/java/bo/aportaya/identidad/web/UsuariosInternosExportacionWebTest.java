package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.ExportarUsuariosInternos;
import bo.aportaya.identidad.aplicacion.GestionarUsuariosInternos;
import bo.aportaya.identidad.aplicacion.ListarUsuariosInternos;
import bo.aportaya.identidad.aplicacion.ResolverNombresDeUsuariosInternos;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** F1.L6.M09 · la exportacion del personal interno: contrato y matriz de autorizacion negativa. */
@PruebaWeb(UsuariosInternosController.class)
@MockitoBean(
        types = {
            bo.aportaya.identidad.aplicacion.GobiernoDeAccesos.class,
            bo.aportaya.identidad.aplicacion.CU08DarDeBaja.class,
            bo.aportaya.identidad.aplicacion.CU08RevisarAccesos.class,
            bo.aportaya.identidad.aplicacion.SolicitudesDeFicha.class,
            bo.aportaya.identidad.aplicacion.CU08InformeDeAccesos.class
        })
class UsuariosInternosExportacionWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU197InvitacionDeOperador invitacionDeOperador;

    @MockitoBean
    private GestionarUsuariosInternos casoDeUso;

    @MockitoBean
    private ListarUsuariosInternos listado;

    @MockitoBean
    private ExportarUsuariosInternos exportacion;

    @MockitoBean
    private ResolverNombresDeUsuariosInternos nombres;

    @Test
    @DisplayName("200 text/csv con el permiso de exportar; el filtro llega tal cual al caso de uso")
    void exporta() throws Exception {
        when(exportacion.exportar(any(), any(), any(), any())).thenReturn("codigoPublico\n");

        mvc.perform(get("/usuarios-internos/exportacion")
                        .param("rol", "TESORERIA")
                        .with(Sesiones.como("INTERNAL_IDENTITY_ADMIN", "USUARIOS_INTERNOS_EXPORTAR")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"usuarios-internos.csv\""))
                .andExpect(content().string("codigoPublico\n"));

        verify(exportacion).exportar(eq(null), eq("TESORERIA"), any(), any());
    }

    @Test
    @DisplayName("400 si lo que se busca llega en la URL: la descarga entera no es la respuesta a esa busqueda")
    void sinBusqueda() throws Exception {
        mvc.perform(get("/usuarios-internos/exportacion")
                        .param("busqueda", "Sintetica")
                        .with(Sesiones.como("INTERNAL_IDENTITY_ADMIN", "USUARIOS_INTERNOS_EXPORTAR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(exportacion);
    }

    @Test
    @DisplayName("401 sin token: no se llama al caso de uso")
    void sinToken() throws Exception {
        mvc.perform(get("/usuarios-internos/exportacion")).andExpect(status().isUnauthorized());
        verifyNoInteractions(exportacion);
    }

    @Test
    @DisplayName("403 con USUARIOS_INTERNOS_LEER (poder leer no es poder exportar)")
    void leerNoAlcanza() throws Exception {
        mvc.perform(get("/usuarios-internos/exportacion")
                        .with(Sesiones.como("INTERNAL_IDENTITY_ADMIN", "USUARIOS_INTERNOS_LEER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(exportacion);
    }

    @Test
    @DisplayName("403 con el rol de otro dominio y un permiso ajeno")
    void rolDeOtroDominio() throws Exception {
        mvc.perform(get("/usuarios-internos/exportacion").with(Sesiones.como("TESORERIA", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(exportacion);
    }

    @Test
    @DisplayName(
            "tipo de respuesta: pedir JSON da el archivo igual, y un rechazo sale en JSON aunque solo se acepte el archivo")
    void tipoDeRespuesta() throws Exception {
        when(exportacion.exportar(any(), any(), any(), any()))
                .thenReturn("codigoPublico\n")
                .thenThrow(new bo.aportaya.plataforma.dominio.ErrorDeNegocio(
                        bo.aportaya.plataforma.dominio.CodigoError.de(1, 1), "No se puede."));

        mvc.perform(get("/usuarios-internos/exportacion")
                        .header("Accept", "application/json")
                        .with(Sesiones.como("INTERNAL_IDENTITY_ADMIN", "USUARIOS_INTERNOS_EXPORTAR")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"));
        mvc.perform(get("/usuarios-internos/exportacion")
                        .header("Accept", "text/csv")
                        .with(Sesiones.como("INTERNAL_IDENTITY_ADMIN", "USUARIOS_INTERNOS_EXPORTAR")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.codigo").value("AP-CU01-01"));
    }
}
