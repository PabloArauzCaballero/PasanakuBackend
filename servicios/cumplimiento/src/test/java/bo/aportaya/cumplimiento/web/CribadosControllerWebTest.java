package bo.aportaya.cumplimiento.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ConsultarCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143CribarContraparte;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143DecidirCoincidencia;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ResolverCribado;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * MKT Ola 2 · CU-143 (lado cumplimiento): el contrato HTTP completo de {@link CribadosController} (L3.H2.M3).
 *
 * <p>Matriz de autorizacion negativa (regla 80.2.3): sin sesion 401; una persona (operador, participante) no criba ni
 * consulta; el servicio que pidio el cribado NO lo resuelve (BFLA); el oficial no criba. Con el permiso correcto:
 * 201/200 con respuesta minima (sin nombre, sin NIT, sin fundamento), 409 AP-CU143-10/-11, 404, 503 con
 * {@code Retry-After} cuando las listas no estan y 400 ante entrada fuera del contrato. Los casos de uso son dobles
 * declarados: su logica se prueba contra PostgreSQL real en {@code cribados/CU143CribadoDeContraparteTest}.
 */
@PruebaWeb(CribadosController.class)
class CribadosControllerWebTest {

    private static final String CLAVE = "aaaaaaaa-0000-4000-8000-000000000001";
    private static final UUID SOCIO = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final UUID CRIBADO = UUID.fromString("00000000-0000-4000-8000-0000000000cc");
    private static final String CUERPO = "{\"tipoContraparte\":\"PERSONA_JURIDICA\",\"referenciaId\":\"" + SOCIO
            + "\",\"razonSocial\":\"Socio Sintetico SRL\",\"nit\":\"1234567\"}";
    private static final String RESOLUCION =
            "{\"decision\":\"DESCARTADA\",\"fundamento\":\"homonimo sin relacion\",\"evidencia\":\"cedula revisada\"}";
    private static final OffsetDateTime CREADO = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU143CribarContraparte cribar;

    @MockitoBean
    private CU143ConsultarCribado consultar;

    @MockitoBean
    private CU143DecidirCoincidencia decidir;

    private static FichaDeCribado ficha(String resultado, int coincidencias, OffsetDateTime resuelto) {
        return new FichaDeCribado(
                CRIBADO, SOCIO, resultado, coincidencias, "DOBLE-DECLARADO-A2-11", true, resuelto, CREADO);
    }

    private static MockHttpServletRequestBuilder cribarCon(String cuerpo) {
        return post("/cribados")
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    private static MockHttpServletRequestBuilder resolverCon(String cuerpo) {
        return post("/cribados/" + CRIBADO + "/resolucion")
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    private static MockHttpServletRequestBuilder consultarCribado() {
        return get("/cribados/" + CRIBADO);
    }

    private void sinTocarCasosDeUso() {
        verifyNoInteractions(cribar, consultar, decidir);
    }

    // ---- autorizacion

    @Test
    @DisplayName("sin sesion: cribar, consultar y resolver responden 401")
    void sinSesion() throws Exception {
        mvc.perform(cribarCon(CUERPO)).andExpect(status().isUnauthorized());
        mvc.perform(consultarCribado()).andExpect(status().isUnauthorized());
        mvc.perform(resolverCon(RESOLUCION)).andExpect(status().isUnauthorized());
        sinTocarCasosDeUso();
    }

    @Test
    @DisplayName("un operador de publicidad (persona) no criba ni consulta por la via de servicio: 403")
    void operadorNo() throws Exception {
        mvc.perform(cribarCon(CUERPO).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        mvc.perform(consultarCribado().with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        sinTocarCasosDeUso();
    }

    @Test
    @DisplayName("un participante, un ANUNCIANTE del portal u otro servicio no tocan cribados: 403")
    void otrosNo() throws Exception {
        for (var sesion : new org.springframework.test.web.servlet.request.RequestPostProcessor[] {
            Sesiones.como("PARTICIPANTE"), Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO"), Sesiones.como("SERVICIO_NUCLEO")
        }) {
            mvc.perform(cribarCon(CUERPO).with(sesion)).andExpect(status().isForbidden());
            mvc.perform(consultarCribado().with(sesion)).andExpect(status().isForbidden());
            mvc.perform(resolverCon(RESOLUCION).with(sesion)).andExpect(status().isForbidden());
        }
        sinTocarCasosDeUso();
    }

    @Test
    @DisplayName("BFLA: SERVICIO_PUBLICIDAD no resuelve (no puede declararse limpio): 403")
    void publicidadNoResuelve() throws Exception {
        mvc.perform(resolverCon(RESOLUCION).with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isForbidden());
        sinTocarCasosDeUso();
    }

    @Test
    @DisplayName("el oficial de cumplimiento no pide cribados (los pide publicidad): 403")
    void oficialNoCriba() throws Exception {
        mvc.perform(cribarCon(CUERPO).with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isForbidden());
        sinTocarCasosDeUso();
    }

    @Test
    @DisplayName(
            "SERVICIO_PUBLICIDAD criba: 201 con resultado, cantidad y versiones; sin nombre ni NIT en la respuesta")
    void cribar201() throws Exception {
        when(cribar.ejecutar(eq(UUID.fromString(CLAVE)), any(), any()))
                .thenReturn(ficha("COINCIDENCIA_POTENCIAL", 1, null));

        mvc.perform(cribarCon(CUERPO).with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cribadoId").value(CRIBADO.toString()))
                .andExpect(jsonPath("$.referenciaId").value(SOCIO.toString()))
                .andExpect(jsonPath("$.resultado").value("COINCIDENCIA_POTENCIAL"))
                .andExpect(jsonPath("$.coincidencias").value(1))
                .andExpect(jsonPath("$.versionesListas").value("DOBLE-DECLARADO-A2-11"))
                .andExpect(jsonPath("$.listasSimuladas").value(true))
                .andExpect(content().string(Matchers.not(Matchers.containsString("Sintetico"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("1234567"))));
    }

    @Test
    @DisplayName("listas no disponibles: 503 AP-CU143-08 con Retry-After y sin cuerpo de negocio (falla cerrado)")
    void listasCaidas503() throws Exception {
        when(cribar.ejecutar(any(), any(), any())).thenThrow(new FuenteDeListas.ListasNoDisponibles("caidas"));

        mvc.perform(cribarCon(CUERPO).with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "30"))
                .andExpect(jsonPath("$.codigo").value("AP-CU143-08"));
    }

    @Test
    @DisplayName(
            "entrada fuera del contrato (sin NIT, NIT con letras, campo no declarado, sin Idempotency-Key): 400 sin cribar")
    void cribarEntradaInvalida() throws Exception {
        var servicio = Sesiones.como("SERVICIO_PUBLICIDAD");
        mvc.perform(cribarCon("{\"tipoContraparte\":\"PERSONA_JURIDICA\",\"referenciaId\":\"" + SOCIO
                                + "\",\"razonSocial\":\"Socio SRL\"}")
                        .with(servicio))
                .andExpect(status().isBadRequest());
        mvc.perform(cribarCon(CUERPO.replace("1234567", "12AB567")).with(servicio))
                .andExpect(status().isBadRequest());
        mvc.perform(cribarCon(CUERPO.replace("}", ",\"resultado\":\"SIN_COINCIDENCIA\"}"))
                        .with(servicio))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/cribados")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO)
                        .with(servicio))
                .andExpect(status().isBadRequest());
        sinTocarCasosDeUso();
    }

    @Test
    @DisplayName("consultar: publicidad y el oficial leen 200; inexistente 404")
    void consultar() throws Exception {
        when(consultar.ejecutar(eq(CRIBADO), any())).thenReturn(Optional.of(ficha("SIN_COINCIDENCIA", 0, null)));

        mvc.perform(consultarCribado().with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("SIN_COINCIDENCIA"));
        mvc.perform(consultarCribado().with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isOk());

        Mockito.reset(consultar);
        when(consultar.ejecutar(any(), any())).thenReturn(Optional.empty());
        mvc.perform(consultarCribado().with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("el oficial resuelve: 200 con DESCARTADA y resueltoEn; el fundamento no vuelve en la respuesta")
    void resolver200() throws Exception {
        when(decidir.resolver(eq(CRIBADO), eq("DESCARTADA"), any(), any(), any()))
                .thenReturn(Optional.of(ficha("DESCARTADA", 1, CREADO.plusHours(1))));

        mvc.perform(resolverCon(RESOLUCION).with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("DESCARTADA"))
                .andExpect(jsonPath("$.resueltoEn").exists())
                .andExpect(content().string(Matchers.not(Matchers.containsString("homonimo"))));
    }

    @Test
    @DisplayName("ya resuelta: 409 AP-CU143-10; sin coincidencias: 409 AP-CU143-11; inexistente: 404")
    void resolverConflictos() throws Exception {
        CU143ResolverCribado.Conflicto yaResuelto = Mockito.mock(CU143ResolverCribado.Conflicto.class);
        when(yaResuelto.codigo()).thenReturn(bo.aportaya.plataforma.dominio.CodigoError.de(143, 10));
        when(yaResuelto.getMessage()).thenReturn("Esa coincidencia ya fue resuelta.");
        when(decidir.resolver(any(), any(), any(), any(), any())).thenThrow(yaResuelto);
        mvc.perform(resolverCon(RESOLUCION).with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU143-10"));

        CU143ResolverCribado.Conflicto nada = Mockito.mock(CU143ResolverCribado.Conflicto.class);
        when(nada.codigo()).thenReturn(bo.aportaya.plataforma.dominio.CodigoError.de(143, 11));
        when(nada.getMessage()).thenReturn("Ese cribado no tiene coincidencias que resolver.");
        Mockito.reset(decidir);
        when(decidir.resolver(any(), any(), any(), any(), any())).thenThrow(nada);
        mvc.perform(resolverCon(RESOLUCION).with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU143-11"));

        Mockito.reset(decidir);
        when(decidir.resolver(any(), any(), any(), any(), any())).thenReturn(Optional.empty());
        mvc.perform(resolverCon(RESOLUCION).with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName(
            "resolucion fuera del contrato (decision SIN_COINCIDENCIA, fundamento corto, sin Idempotency-Key): 400 sin resolver")
    void resolverEntradaInvalida() throws Exception {
        var oficial = Sesiones.como("OFICIAL_CUMPLIMIENTO");
        mvc.perform(resolverCon(
                                "{\"decision\":\"SIN_COINCIDENCIA\",\"fundamento\":\"homonimo sin relacion\",\"evidencia\":\"cedula revisada\"}")
                        .with(oficial))
                .andExpect(status().isBadRequest());
        mvc.perform(resolverCon("{\"decision\":\"DESCARTADA\",\"fundamento\":\"corto\"}")
                        .with(oficial))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/cribados/" + CRIBADO + "/resolucion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RESOLUCION)
                        .with(oficial))
                .andExpect(status().isBadRequest());
        sinTocarCasosDeUso();
    }

    // ---- R0-H13: roles internos con sus permisos reales (infra/seeders/minimos/10-roles-y-permisos.json) → 403

    static Stream<Arguments> rolesInternos() {
        return Stream.of(
                Arguments.of("ADMIN_PLATAFORMA", new String[] {"ACCESOS_ADMINISTRAR", "AUDITORIA_LEER", "BACKOFFICE"}),
                Arguments.of("SUPERVISOR_CUMPLIMIENTO", new String[] {"BLOQUEO_AUTORIDAD_LEVANTAR", "AUDITORIA_LEER"}),
                Arguments.of(
                        "ANALISTA_CUMPLIMIENTO",
                        new String[] {"CUMPLIMIENTO_ALERTAS", "CUMPLIMIENTO_EVALUAR", "CUMPLIMIENTO_CASOS"}),
                Arguments.of("AUDITOR_INTERNO", new String[] {"AUDITORIA_LEER", "BACKOFFICE"}),
                Arguments.of("OPERADOR_PUBLICIDAD", new String[] {"PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_LIQUIDAR"}),
                Arguments.of(
                        "INTERNAL_IDENTITY_ADMIN",
                        new String[] {"USUARIOS_INTERNOS_GESTIONAR", "ACCESOS_ADMINISTRAR"}));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rolesInternos")
    @DisplayName("R0-H13 · un rol interno que no es el oficial no criba, no consulta y no resuelve: 403")
    void rolInternoNo(String rol, String[] permisos) throws Exception {
        var sesion = Sesiones.como(rol, permisos);
        mvc.perform(cribarCon(CUERPO).with(sesion)).andExpect(status().isForbidden());
        mvc.perform(consultarCribado().with(sesion)).andExpect(status().isForbidden());
        mvc.perform(resolverCon(RESOLUCION).with(sesion)).andExpect(status().isForbidden());
        sinTocarCasosDeUso();
    }

    private static MockHttpServletRequestBuilder pedirDatosCon(String cuerpo) {
        return post("/cribados/" + CRIBADO + "/pedidos-de-datos")
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName("cuatro ojos: quien intervino recibe 403 AP-CU143-15; si no se sabe, 503 con Retry-After")
    void cuatroOjos() throws Exception {
        when(decidir.resolver(any(), any(), any(), any(), any())).thenThrow(new CU143DecidirCoincidencia.Intervino());
        mvc.perform(resolverCon(RESOLUCION).with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-CU143-15"));
        Mockito.reset(decidir);
        when(decidir.resolver(any(), any(), any(), any(), any()))
                .thenThrow(new CU143DecidirCoincidencia.NoSeSupoQuienIntervino());
        mvc.perform(resolverCon(RESOLUCION).with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU143-08"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Retry-After", "30"));
    }

    @Test
    @DisplayName(
            "pedir datos: el oficial 200; fuera de la lista, sin datos o sin motivo 400; otro rol 403; sin sesión 401")
    void pedirDatos() throws Exception {
        String valido = "{\"datos\":[\"DOMICILIO\"],\"fundamento\":\"Falta comparar el domicilio\"}";
        when(decidir.pedirDatos(eq(CRIBADO), eq(java.util.List.of("DOMICILIO")), any(), any()))
                .thenReturn(Optional.of(ficha("COINCIDENCIA_POTENCIAL", 1, null)));
        mvc.perform(pedirDatosCon(valido).with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("COINCIDENCIA_POTENCIAL"));
        Mockito.clearInvocations(decidir);
        for (String invalido : new String[] {
            "{\"datos\":[],\"fundamento\":\"Falta comparar el domicilio\"}",
            "{\"datos\":[\"PORQUE_ESTA_EN_LA_LISTA\"],\"fundamento\":\"Falta comparar el domicilio\"}",
            "{\"datos\":[\"DOMICILIO\"]}"
        }) {
            mvc.perform(pedirDatosCon(invalido).with(Sesiones.como("OFICIAL_CUMPLIMIENTO")))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(pedirDatosCon(valido).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        mvc.perform(pedirDatosCon(valido)).andExpect(status().isUnauthorized());
        verifyNoInteractions(cribar);
        Mockito.verify(decidir, Mockito.never()).pedirDatos(any(), any(), any(), any());
    }
}
