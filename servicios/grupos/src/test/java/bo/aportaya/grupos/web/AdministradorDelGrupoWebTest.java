package bo.aportaya.grupos.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo;
import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo;
import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU68Postular;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.CanjearInvitacion;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * dec9 lote5 · {@code GET /grupos/{grupoId}/administrador/propio}: si quien llama administra ese grupo, lo que
 * pregunta {@code organizador} antes de tocar sus tareas (BOLA). Productor del contrato; el consumidor es
 * {@code AdministradoresDeGrupoPorHttp}. Exige {@code GRUPO_ADMINISTRAR}; sin el 403 y sin token 401, sin llegar a la
 * consulta. Tres niveles: correcto (true y false), limite (el backoffice no cuenta: lo decide la consulta) e invalido.
 */
@PruebaWeb(
        value = GruposController.class,
        properties = {
            "aportaya.tarifas.codigo-tarifario=TAR-2026",
            "aportaya.grupo.afinidad-neutra=0.50",
            "aportaya.grupo.servicio-de-licencia=http://cumplimiento:8080",
            "aportaya.grupo.tope-de-reenvios-de-invitacion=3",
        })
@MockitoBean(types = bo.aportaya.grupos.aplicacion.CU69EnlaceDeGrupo.class)
@org.springframework.context.annotation.Import(RespuestasAOtrosServicios.class)
class AdministradorDelGrupoWebTest {

    private static final UUID GRUPO = UUID.fromString("d9150000-0000-4000-8000-000000000011");
    private static final String RUTA = "/grupos/{id}/administrador/propio";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CanjearInvitacion canjearInvitacion;

    @MockitoBean
    private CU20CrearGrupo cu20;

    @MockitoBean
    private CU59CalcularPlazo cu59;

    @MockitoBean
    private CU64TraspasarCupo cu64;

    @MockitoBean
    private CU65Retirarse cu65;

    @MockitoBean
    private CU68Postular cu68;

    @MockitoBean
    private CU68AceptarIngreso cu68Decision;

    @MockitoBean
    private InvitacionesWeb invitaciones;

    @MockitoBean
    private AdmisionDelGrupo admision;

    @MockitoBean
    private CU69Invitar cu69;

    @MockitoBean
    private Consultas consultas;

    @MockitoBean
    private HechosDeOtrosServicios afuera;

    @MockitoBean
    private IntegrantesDelGrupo integrantesDelGrupo;

    @MockitoBean
    private GruposDeBackoffice gruposDeBackoffice;

    @Test
    @DisplayName("correcto · el administrador del grupo recibe administra=true con solo grupoId y administra")
    void administra() throws Exception {
        when(consultas.administraElGrupo(eq(GRUPO), any())).thenReturn(true);

        mvc.perform(get(RUTA, GRUPO).with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grupoId").value(GRUPO.toString()))
                .andExpect(jsonPath("$.administra").value(true))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName(
            "limite · quien tiene el permiso pero no administra ESE grupo recibe administra=false (200, sin distinguir si existe)")
    void noAdministra() throws Exception {
        when(consultas.administraElGrupo(eq(GRUPO), any())).thenReturn(false);

        mvc.perform(get(RUTA, GRUPO).with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.administra").value(false));
    }

    @ParameterizedTest(name = "invalido · {0} con {1} pregunta: 403 y no se lee nada")
    @CsvSource({
        "PARTICIPANTE, BILLETERA_VER",
        "ORGANIZADOR, BILLETERA_VER",
        "PARTICIPANTE, SERVICIO_GARANTIA",
        "OPERADOR, ENTREGA_EJECUTAR"
    })
    void sinPermiso(String rol, String permiso) throws Exception {
        mvc.perform(get(RUTA, GRUPO).with(Sesiones.como(rol, permiso))).andExpect(status().isForbidden());
        verifyNoInteractions(consultas);
    }

    @Test
    @DisplayName("invalido · sin token 401; un id mal formado 400; ninguno llega a la consulta")
    void sinTokenYMalFormado() throws Exception {
        mvc.perform(get(RUTA, GRUPO)).andExpect(status().isUnauthorized());
        mvc.perform(get("/grupos/no-es-un-uuid/administrador/propio")
                        .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(consultas);
    }
}
