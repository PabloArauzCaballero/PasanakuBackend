package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.dominio.SegregacionDeFunciones;
import bo.aportaya.identidad.dominio.SegregacionDeFunciones.Par;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * R-SEG-04 con los codigos del catalogo REAL. La version anterior comparaba {@code ENTREGAS_AUTORIZAR} y nunca se
 * disparaba, porque la semilla dice {@code ENTREGA_AUTORIZAR}: por eso esta prueba lee la semilla en vez de repetir los
 * codigos de memoria.
 */
class SegregacionDeFuncionesTest {

    /** La lista cerrada de P-3 tal como la siembra `par_incompatible`; el catalogo real lo prueba ParIncompatibleCatalogoTest. */
    private static final List<Par> PARES = List.of(
            new Par("ENTREGA_AUTORIZAR", "ENTREGA_EJECUTAR"),
            new Par("CONTABILIDAD_ERP_CUENTAS_POR_PAGAR", "CONTABILIDAD_ERP_PAGAR"),
            new Par("BLOQUEO_AUTORIDAD_REGISTRAR", "BLOQUEO_AUTORIDAD_LEVANTAR"),
            new Par("PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_APROBAR_CAMPANA"),
            new Par("PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_MODERAR"),
            new Par("PUBLICIDAD_ADMINISTRAR", "PUBLICIDAD_APROBAR_CAMPANA"),
            new Par("PUBLICIDAD_ADMINISTRAR", "PUBLICIDAD_MODERAR"),
            new Par("PUBLICIDAD_APROBAR_CAMPANA", "PUBLICIDAD_MODERAR"),
            new Par("PUSH_CAMPANA_GESTIONAR", "PUSH_CAMPANA_APROBAR"),
            new Par("CONTABILIDAD_ERP_CERRAR", "ENTREGA_EJECUTAR"),
            new Par("CONTABILIDAD_ERP_CERRAR", "CONTABILIDAD_ERP_PAGAR"),
            new Par("REVERSO_AUTORIZAR", "ENTREGA_EJECUTAR"),
            new Par("TESORERIA_OPERAR", "RESTITUCION_AUTORIZAR"),
            new Par("REPARTO_RECARGOS_PREPARAR", "REPARTO_RECARGOS_AUTORIZAR"));

    private static final Path SEMILLA = Path.of("infra", "seeders", "minimos", "10-roles-y-permisos.json");

    @ParameterizedTest(name = "P-3 · {0} con {1} es incompatible, en cualquier orden")
    @CsvSource({
        "ENTREGA_AUTORIZAR, ENTREGA_EJECUTAR",
        "CONTABILIDAD_ERP_CUENTAS_POR_PAGAR, CONTABILIDAD_ERP_PAGAR",
        "BLOQUEO_AUTORIDAD_REGISTRAR, BLOQUEO_AUTORIDAD_LEVANTAR",
        "PUBLICIDAD_ANUNCIANTES, PUBLICIDAD_APROBAR_CAMPANA",
        "PUBLICIDAD_ANUNCIANTES, PUBLICIDAD_MODERAR",
        "PUBLICIDAD_ADMINISTRAR, PUBLICIDAD_APROBAR_CAMPANA",
        "PUBLICIDAD_ADMINISTRAR, PUBLICIDAD_MODERAR",
        "PUBLICIDAD_APROBAR_CAMPANA, PUBLICIDAD_MODERAR",
        "PUSH_CAMPANA_GESTIONAR, PUSH_CAMPANA_APROBAR",
        "CONTABILIDAD_ERP_CERRAR, ENTREGA_EJECUTAR",
        "CONTABILIDAD_ERP_CERRAR, CONTABILIDAD_ERP_PAGAR",
        "REVERSO_AUTORIZAR, ENTREGA_EJECUTAR",
        "TESORERIA_OPERAR, RESTITUCION_AUTORIZAR",
        "REPARTO_RECARGOS_PREPARAR, REPARTO_RECARGOS_AUTORIZAR"
    })
    void cadaParDecididoSeDetecta(String uno, String otro) {
        assertThat(SegregacionDeFunciones.viola(Set.of(uno, otro, "AUDITORIA_LEER"), PARES))
                .isTrue();
        assertThat(SegregacionDeFunciones.viola(Set.of(otro, uno), PARES)).isTrue();
        assertThat(SegregacionDeFunciones.conflicto(Set.of(uno, otro), PARES)).contains(uno + " con " + otro);
    }

    @ParameterizedTest(name = "P-3 · {0} sin su par no es conflicto")
    @CsvSource({
        "ENTREGA_AUTORIZAR",
        "ENTREGA_EJECUTAR",
        "BLOQUEO_AUTORIDAD_REGISTRAR",
        "BLOQUEO_AUTORIDAD_LEVANTAR",
        "CONTABILIDAD_ERP_PAGAR",
        "PUBLICIDAD_APROBAR_CAMPANA"
    })
    void unLadoSoloNoEsConflicto(String permiso) {
        assertThat(SegregacionDeFunciones.conflicto(Set.of(permiso, "AUDITORIA_LEER"), PARES))
                .isEmpty();
    }

    @Test
    @DisplayName("los pares de autorizar y ejecutar distintos no se cruzan: autorizar una entrega y levantar un bloqueo"
            + " no es conflicto")
    void paresDistintosNoSeCruzan() {
        assertThat(SegregacionDeFunciones.viola(Set.of("ENTREGA_AUTORIZAR", "BLOQUEO_AUTORIDAD_LEVANTAR"), PARES))
                .isFalse();
    }

    @Test
    @DisplayName("cada codigo de la tabla de pares existe en el catalogo sembrado")
    void losCodigosSonDelCatalogo() throws IOException {
        Set<String> catalogo = permisosDelCatalogo();

        for (Par par : PARES) {
            assertThat(catalogo).as("par %s", par).contains(par.uno(), par.otro());
        }
    }

    @Test
    @DisplayName("ningun rol sembrado rompe la segregacion por si solo: si no, nadie podria recibirlo")
    void ningunRolSembradoLaRompe() throws IOException {
        Map<String, Set<String>> roles = permisosPorRol();

        assertThat(roles)
                .containsKeys("TESORERIA", "OFICIAL_CUMPLIMIENTO", "SUPERVISOR_CUMPLIMIENTO", "APROBADOR_PUBLICIDAD");
        roles.forEach((rol, permisos) -> assertThat(SegregacionDeFunciones.conflicto(permisos, PARES))
                .as("rol %s", rol)
                .isEmpty());
    }

    @Test
    @DisplayName("P-3 · quien registra un bloqueo por autoridad (oficial) no lo levanta: lo levanta el supervisor")
    void elBloqueoLoLevantaOtroRol() throws IOException {
        Map<String, Set<String>> roles = permisosPorRol();

        assertThat(roles.get("OFICIAL_CUMPLIMIENTO"))
                .contains("BLOQUEO_AUTORIDAD_REGISTRAR")
                .doesNotContain("BLOQUEO_AUTORIDAD_LEVANTAR");
        assertThat(roles.get("SUPERVISOR_CUMPLIMIENTO"))
                .contains("BLOQUEO_AUTORIDAD_LEVANTAR")
                .doesNotContain("BLOQUEO_AUTORIDAD_REGISTRAR");
    }

    @Test
    @DisplayName("P-3 · publicidad son tres personas: alta de anunciantes, aprobacion de campanas y moderacion en roles"
            + " distintos")
    void publicidadEnTresRoles() throws IOException {
        Map<String, Set<String>> roles = permisosPorRol();

        assertThat(roles.get("OPERADOR_PUBLICIDAD"))
                .contains("PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_LIQUIDAR")
                .doesNotContain("PUBLICIDAD_APROBAR_CAMPANA");
        assertThat(roles.get("APROBADOR_PUBLICIDAD"))
                .contains("PUBLICIDAD_APROBAR_CAMPANA")
                .doesNotContain("PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_MODERAR");
        assertThat(roles.get("MODERADOR_CONTENIDO")).contains("PUBLICIDAD_MODERAR");
        // D-2: el administrador ve y administra publicidad; el alta de anunciantes y socios no es suya.
        for (String admin : java.util.List.of("ADMIN_PLATAFORMA", "SUPER_ADMIN")) {
            assertThat(roles.get(admin))
                    .contains("PUBLICIDAD_ADMINISTRAR")
                    .doesNotContain("PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_APROBAR_CAMPANA", "PUBLICIDAD_MODERAR");
        }
    }

    /**
     * Lo unico que un rol equivalente NO hereda, permiso por permiso (ADR-095, 2026-12-25). Son rutas que antes pedian el codigo
     * del otro rol: heredarlas seria dar un acceso que hoy no tiene. Falla si falta otro permiso y tambien si uno de estos sobra.
     */
    private static final Map<String, Set<String>> EXCEPCIONES_A_D6 = Map.of(
            // Hasta que se responda que permisos conservan los superadministradores (D-1 y D-2).
            "SUPER_ADMIN",
            Set.of(
                    "ORGANIZADOR_SANCION_APLICAR",
                    "ORGANIZADOR_APELACION_RESOLVER",
                    "AUTOMATIZACION_REGLA_DEFINIR",
                    "AUTOMATIZACION_REGLA_ACTIVAR",
                    "OBLIGACIONES_GENERAR",
                    "PROVEEDOR_PAGO_REGISTRAR",
                    "PAGO_SIMULAR",
                    "INVERSIONES_PROCESAR",
                    "INVERSIONES_SINCRONIZAR",
                    "GRUPO_ADMINISTRADOR_SUSTITUIR",
                    "AVISO_INTERNO_EMITIR",
                    "PLANTILLA_MENSAJE_PROPONER",
                    "PLANTILLA_MENSAJE_DECIDIR",
                    "PROVEEDOR_MENSAJERIA_PROPONER",
                    "PROVEEDOR_MENSAJERIA_DECIDIR"),
            // Calificar reputacion pedia el cargo SOPORTE por su nombre: el agente no lo gana.
            "SUPPORT_AGENT",
            Set.of("REPUTACION_CALCULAR"));

    /** Lo unico que un rol equivalente tiene de MAS (condicion 280): SUPER_ADMIN conserva la lectura del libro. Falla si sobra otro. */
    private static final Map<String, Set<String>> ADICIONES_A_D6 =
            Map.of("SUPER_ADMIN", Set.of("CONTABILIDAD_LIBRO_LEER"));

    @ParameterizedTest(name = "D6 · {0} hereda los permisos de {1}")
    @CsvSource({
        "SUPER_ADMIN, ADMIN_PLATAFORMA",
        "RISK_MANAGER, RESPONSABLE_RIESGOS",
        "COMPLIANCE_MANAGER, OFICIAL_CUMPLIMIENTO",
        "COMPLIANCE_ANALYST, ANALISTA_CUMPLIMIENTO",
        "FINANCE_MANAGER, TESORERIA",
        "AUDITOR_READONLY, AUDITOR_INTERNO",
        "SUPPORT_AGENT, SOPORTE"
    })
    void losRolesNuevosDeAtlasHeredanElDeSuEquivalente(String nuevo, String equivalente) throws IOException {
        Map<String, Set<String>> roles = permisosPorRol();

        assertThat(roles.get(equivalente)).isNotEmpty();
        Set<String> excepciones = EXCEPCIONES_A_D6.getOrDefault(nuevo, Set.of());
        assertThat(roles.get(equivalente)).containsAll(excepciones);
        Set<String> heredados = new TreeSet<>(roles.get(equivalente));
        heredados.removeAll(excepciones);
        Set<String> adiciones = ADICIONES_A_D6.getOrDefault(nuevo, Set.of());
        assertThat(adiciones).noneMatch(roles.get(equivalente)::contains);
        heredados.addAll(adiciones);
        assertThat(roles.get(nuevo)).as("permisos de %s", nuevo).containsExactlyInAnyOrderElementsOf(heredados);
    }

    @Test
    @DisplayName("D6 · MERCHANT_OPERATIONS queda sin permisos: comercios esta fuera del alcance de Pasanaku")
    void merchantOperationsNoOtorgaNada() throws IOException {
        assertThat(permisosPorRol().get("MERCHANT_OPERATIONS")).isEmpty();
    }

    private static Set<String> permisosDelCatalogo() throws IOException {
        Set<String> codigos = new HashSet<>();
        for (JsonNode fila : bloque("permiso").get("filas")) {
            codigos.add(fila.get("codigo").asText());
        }
        return codigos;
    }

    private static Map<String, Set<String>> permisosPorRol() throws IOException {
        Map<String, Set<String>> roles = new TreeMap<>();
        for (JsonNode fila : bloque("rol").get("filas")) {
            roles.put(fila.get("codigo").asText(), new TreeSet<>());
        }
        for (JsonNode fila : bloque("rol_permiso").get("filas")) {
            roles.get(fila.get("rol_id").get("codigo").asText())
                    .add(fila.get("permiso_id").get("codigo").asText());
        }
        return roles;
    }

    private static JsonNode bloque(String tabla) throws IOException {
        JsonNode semilla = new ObjectMapper().readTree(Files.readString(raiz().resolve(SEMILLA)));
        for (JsonNode bloque : semilla.get("bloques")) {
            if (tabla.equals(bloque.path("tabla").asText())) {
                return bloque;
            }
        }
        throw new IllegalStateException("La semilla no tiene el bloque " + tabla);
    }

    /** Sube desde el directorio del modulo hasta el que tiene {@code infra/seeders/}. */
    private static Path raiz() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isDirectory(p.resolve("infra/seeders"))) {
            p = p.getParent();
        }
        if (p == null) {
            throw new IllegalStateException("No se encontro la raiz del repositorio (infra/seeders/)");
        }
        return p;
    }
}
