package bo.aportaya.auditoria.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.auditoria.aplicacion.CU159GestionarIncidente;
import bo.aportaya.auditoria.aplicacion.ConsultarOperacionDePlataforma;
import bo.aportaya.auditoria.aplicacion.RegistrarOperacionDePlataforma;
import bo.aportaya.auditoria.dominio.DespliegueHecho;
import bo.aportaya.auditoria.dominio.IncidenteOperativo;
import bo.aportaya.auditoria.dominio.RegistroDeOperacion;
import bo.aportaya.auditoria.dominio.RespaldoHecho;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** L6 · {@code /plataforma} in HTTP: contract shape, the 401 of the signed receivers and the authorization matrix. */
@PruebaWeb(PlataformaController.class)
class PlataformaWebTest {

    private static final String CLAVE = "a0000000-0000-4000-8000-0000000000c1";
    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-0000000000d1");
    private static final String FIRMADO = "{\"cargaUtil\":\"{}\",\"firma\":\"" + "a".repeat(64) + "\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RegistrarOperacionDePlataforma registrar;

    @MockitoBean
    private ConsultarOperacionDePlataforma consultar;

    @MockitoBean
    private CU159GestionarIncidente cu159;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU189RegistrarErrorDeCliente cu189;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU190AtenderErroresDeClientes cu190;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU191AtenderColasMuertas cu191;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU191ListarEnviosFallidos enviosFallidos;

    private static final IncidenteOperativo DETECTADO = new IncidenteOperativo(
            ID,
            "INC-20261212-AB12",
            "Cobros lentos",
            "SEV2",
            "aportes",
            "DETECTADO",
            OffsetDateTime.parse("2026-12-12T10:00:00Z"),
            Optional.empty(),
            40);

    @Test
    @DisplayName("correcto · receptor sin sesion: 201 nuevo, 200 duplicado")
    void receptor() throws Exception {
        when(registrar.despliegue(eq("{}"), any(), any())).thenReturn(new RegistroDeOperacion(ID, false));
        mvc.perform(post("/plataforma/despliegues/registros")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(FIRMADO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.duplicado").value(false));
        when(registrar.respaldo(eq("{}"), any(), any())).thenReturn(new RegistroDeOperacion(ID, true));
        mvc.perform(post("/plataforma/respaldos/registros")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(FIRMADO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ID.toString()));
    }

    @Test
    @DisplayName("invalido · firma rechazada: 401 sin cuerpo que explique por que")
    void firmaRechazada() throws Exception {
        when(registrar.despliegue(any(), any(), any()))
                .thenThrow(new bo.aportaya.auditoria.aplicacion.FirmaRechazada());
        mvc.perform(post("/plataforma/despliegues/registros")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(FIRMADO))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$").doesNotExist());
    }

    @Test
    @DisplayName("invalido · firma que no es hex de 64 o un campo de mas: 400 sin llegar al caso de uso")
    void cuerpoEstricto() throws Exception {
        mvc.perform(post("/plataforma/despliegues/registros")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cargaUtil\":\"{}\",\"firma\":\"zz\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/plataforma/respaldos/registros")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(FIRMADO.replace("}", ",\"rol\":\"x\"}")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(registrar);
    }

    @Test
    @DisplayName("invalido · con el permiso de auditoria solo, despliegues y respaldos responden 403")
    void auditoriaNoAbreSistemas() throws Exception {
        for (String ruta : new String[] {"/plataforma/despliegues", "/plataforma/respaldos"}) {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(ruta)
                            .with(Sesiones.como("CONTABILIDAD", "AUDITORIA_LEER")))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(consultar);
    }

    @Test
    @DisplayName("correcto · listados con TABLERO_SISTEMAS_VER: forma del contrato, opcionales ausentes")
    void listados() throws Exception {
        var t = OffsetDateTime.parse("2026-12-12T10:00:00Z");
        when(consultar.despliegues(eq(7), eq(Optional.of("aportes")), any()))
                .thenReturn(new ConsultarOperacionDePlataforma.Historial(
                        t.minusDays(7),
                        t,
                        List.of(new DespliegueHecho(
                                ID,
                                "aportes",
                                Optional.empty(),
                                "test",
                                Optional.empty(),
                                t,
                                "FALLIDO",
                                "auto",
                                "AUTODESPLIEGUE"))));
        mvc.perform(get("/plataforma/despliegues?dias=7&servicio=aportes")
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].resultado").value("FALLIDO"))
                .andExpect(jsonPath("$.items[0].sha").doesNotExist());
        when(consultar.respaldos(anyInt(), any()))
                .thenReturn(List.of(new RespaldoHecho(
                        ID, "despliegue", "r.dump", 10L, "f".repeat(64), "EXITOSO", t, Optional.empty())));
        mvc.perform(get("/plataforma/respaldos").with(Sesiones.como("AUDITOR_INTERNO", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].tamanoBytes").value(10))
                .andExpect(jsonPath("$.items[0].ultimaRestauracionProbadaEn").doesNotExist());
    }

    @Test
    @DisplayName("autorizacion · listados: 403 con otro tablero, 401 sin sesion")
    void listadosSinPermiso() throws Exception {
        mvc.perform(get("/plataforma/despliegues").with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/plataforma/respaldos")).andExpect(status().isUnauthorized());
        verifyNoInteractions(consultar);
    }

    @Test
    @DisplayName("correcto · declarar con INCIDENTE_GESTIONAR: 201 con el incidente en DETECTADO")
    void declarar() throws Exception {
        when(cu159.declarar(any(), any())).thenReturn(DETECTADO);
        mvc.perform(
                        post("/plataforma/incidentes")
                                .with(Sesiones.como("SYSTEMS_ADMIN", "INCIDENTE_GESTIONAR"))
                                .header("Idempotency-Key", CLAVE)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {"titulo":"Cobros lentos","severidad":"SEV2","sistemaAfectado":"aportes",
                                 "descripcion":"Latencia alta en cobros","impactoUsuarios":40}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("DETECTADO"))
                .andExpect(jsonPath("$.codigo").value("INC-20261212-AB12"));
    }

    @Test
    @DisplayName("autorizacion · gestionar incidentes: 403 solo con ver el tablero, 403 con otro rol, 401 sin sesion")
    void gestionarSinPermiso() throws Exception {
        String cuerpo = "{\"desde\":\"DETECTADO\",\"hacia\":\"MITIGADO\",\"nota\":\"mitigado\"}";
        mvc.perform(post("/plataforma/incidentes/" + ID + "/etapa")
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isForbidden());
        mvc.perform(post("/plataforma/incidentes/" + ID + "/etapa")
                        .with(Sesiones.comoOtro("TESORERIA", "TESORERIA_OPERAR"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isForbidden());
        mvc.perform(post("/plataforma/incidentes/" + ID + "/etapa")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu159);
    }
}
