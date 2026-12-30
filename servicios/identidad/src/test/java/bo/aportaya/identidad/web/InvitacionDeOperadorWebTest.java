package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU197InvitacionDeOperador;
import bo.aportaya.identidad.dominio.InvitacionEmitida;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-197 · Autorizacion y forma de consultar y reenviar la invitacion de un operador. */
@PruebaWeb(UsuariosInternosController.class)
@MockitoBean(
        types = {
            bo.aportaya.identidad.aplicacion.GestionarUsuariosInternos.class,
            bo.aportaya.identidad.aplicacion.ListarUsuariosInternos.class,
            bo.aportaya.identidad.aplicacion.ResolverNombresDeUsuariosInternos.class,
            bo.aportaya.identidad.aplicacion.GobiernoDeAccesos.class,
            bo.aportaya.identidad.aplicacion.CU08DarDeBaja.class,
            bo.aportaya.identidad.aplicacion.CU08RevisarAccesos.class,
            bo.aportaya.identidad.aplicacion.SolicitudesDeFicha.class,
            bo.aportaya.identidad.aplicacion.CU08InformeDeAccesos.class,
            bo.aportaya.identidad.aplicacion.ExportarUsuariosInternos.class
        })
class InvitacionDeOperadorWebTest {

    private static final UUID ID = UUID.fromString("11111111-2222-4333-8444-555555555555");
    private static final String RUTA = "/usuarios-internos/{id}/invitacion";
    private static final String MOTIVO = "{\"motivo\":\"No le llegó el correo\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU197InvitacionDeOperador invitacion;

    @Test
    @DisplayName("correcto: quien lee ve el estado y quien gestiona reenvia; el correo vuelve enmascarado")
    void correcto() throws Exception {
        var ahora = OffsetDateTime.parse("2026-12-25T12:00:00Z");
        when(invitacion.consultar(eq(ID), any()))
                .thenReturn(Optional.of(new CU197InvitacionDeOperador.Estado(
                        CU197InvitacionDeOperador.Situacion.ENVIADA,
                        Optional.of(
                                new InvitacionEmitida("ENVIADO", "o***@example.com", ahora, ahora, ahora.plusDays(3))),
                        false,
                        ahora.plusMinutes(5))));
        when(invitacion.reenviar(eq(ID), any(), any(), any(), any())).thenReturn(true);

        mvc.perform(get(RUTA, ID).with(Sesiones.como("BACKOFFICE", "USUARIOS_INTERNOS_LEER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ENVIADA"))
                .andExpect(jsonPath("$.destinoEnmascarado").value("o***@example.com"))
                .andExpect(jsonPath("$.puedeReenviar").value(false));
        mvc.perform(post(RUTA, ID)
                        .with(Sesiones.como("BACKOFFICE", "USUARIOS_INTERNOS_GESTIONAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MOTIVO))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("invalido: sin token 401; solo lectura no reenvia y un participante no consulta (403)")
    void sinPermiso() throws Exception {
        mvc.perform(get(RUTA, ID)).andExpect(status().isUnauthorized());
        mvc.perform(post(RUTA, ID).contentType(MediaType.APPLICATION_JSON).content(MOTIVO))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(RUTA, ID)
                        .with(Sesiones.como("BACKOFFICE", "USUARIOS_INTERNOS_LEER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MOTIVO))
                .andExpect(status().isForbidden());
        mvc.perform(get(RUTA, ID).with(Sesiones.como("PARTICIPANTE"))).andExpect(status().isForbidden());
        verifyNoInteractions(invitacion);
    }

    @Test
    @DisplayName("invalido: un id que no es de personal interno, 404; indicar otro correo o no dar motivo, 400")
    void entradaInvalida() throws Exception {
        when(invitacion.consultar(any(), any())).thenReturn(Optional.empty());
        var gestor = Sesiones.como("BACKOFFICE", "USUARIOS_INTERNOS_GESTIONAR", "USUARIOS_INTERNOS_LEER");
        mvc.perform(get(RUTA, ID).with(gestor)).andExpect(status().isNotFound());
        mvc.perform(post(RUTA, ID)
                        .with(gestor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MOTIVO))
                .andExpect(status().isNotFound());
        for (String malo : new String[] {"{}", "{\"motivo\":\"No le llegó\",\"correo\":\"otro@example.com\"}"}) {
            mvc.perform(post(RUTA, ID)
                            .with(gestor)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(malo))
                    .andExpect(status().isBadRequest());
        }
    }
}
