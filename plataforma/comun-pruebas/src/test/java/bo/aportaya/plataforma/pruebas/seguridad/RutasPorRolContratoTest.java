package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * ADR-095 · una ruta del personal interno pide un PERMISO, no el codigo de un rol: los pares incompatibles (R-SEG-21)
 * comparan permisos, y a una ruta que pide un rol no la ven.
 *
 * <p>Las rutas se leen del codigo en cada corrida. Las que ya pedian un rol estan en {@code rutas-por-rol.txt}, una por
 * linea, y se van sacando a medida que se convierten: la lista solo puede achicarse.
 */
class RutasPorRolContratoTest {

    private static final Pattern ANOTACION =
            Pattern.compile("@(?:Permiso|PermisoAlternativo)\\s*\\(((?:[^()\"]|\"[^\"]*\")*)\\)");
    private static final Pattern METODO = Pattern.compile("\\bpublic\\s+[^;{}=()]*?\\b(\\w+)\\s*\\(");
    private static final Pattern CADENA = Pattern.compile("\"([^\"]*)\"");
    private static final Pattern NOMBRE = Pattern.compile("\\b[A-Za-z_][\\w.]*\\b");
    private static final Pattern CONSTANTE = Pattern.compile("\\bString\\s+(\\w+)\\s*=\\s*\"([^\"]*)\"");
    private static final Pattern OTRA_FORMA_DE_PEDIR_ROL = Pattern.compile(
            "\\b(?:hasRole|hasAnyRole|hasAuthority|hasAnyAuthority)\\s*\\(|@(?:PreAuthorize|PostAuthorize|Secured|RolesAllowed)\\b");

    /** Los de la app, los socios y los servicios: no son personal interno y los pares no les aplican. */
    private static final Set<String> AJENOS_AL_PERSONAL = Set.of("PARTICIPANTE", "ORGANIZADOR", "ANUNCIANTE");

    private static Path raiz;
    private static Set<String> rolesInternos;
    /** Con repeticiones: dos metodos con el mismo nombre y rol son dos rutas. */
    private static List<String> encontradas;

    private static final List<String> ILEGIBLES = new ArrayList<>();
    private static final List<String> POR_OTRO_MEDIO = new ArrayList<>();

    @BeforeAll
    static void leer() {
        raiz = MapaDeSeguridad.delRepositorio().raiz();
        rolesInternos = rolesInternos();
        encontradas = new ArrayList<>();
        Map<String, Map<String, Set<String>>> constantesPorServicio = new HashMap<>();
        for (Path archivo : fuentes()) {
            leerConstantes(
                    texto(archivo), constantesPorServicio.computeIfAbsent(servicioDe(archivo), k -> new HashMap<>()));
        }
        for (Path archivo : fuentes()) {
            String servicio = servicioDe(archivo);
            recorrer(servicio, archivo, texto(archivo), constantesPorServicio.get(servicio));
        }
    }

    @Test
    @DisplayName("rechaza: una ruta nueva que pide el codigo de un rol interno, o una de la lista que ya no lo pide")
    void ningunaRutaNuevaPideUnRol() {
        assertThat(encontradas)
                .as(
                        "pedi un permiso del catalogo en vez del rol; si ya lo cambiaste, borra la linea de rutas-por-rol.txt")
                .containsExactlyInAnyOrderElementsOf(registro().declaradas());
    }

    @Test
    @DisplayName("rechaza: una mencion del registro sin su motivo")
    void cadaMencionTieneSuMotivo() {
        assertThat(registro().sinMotivo())
                .as("escribi «| motivo» al final de la linea")
                .isEmpty();
    }

    @Test
    @DisplayName("rechaza: una linea nueva en el registro, aunque traiga motivo: la lista solo se achica")
    void laListaSoloSeAchica() {
        assertThat(registro().declaradas())
                .as("el registro no admite menciones nuevas; al sacar una, sacala tambien de MencionesDeCargo.TECHO")
                .containsExactlyInAnyOrderElementsOf(MencionesDeCargo.TECHO);
    }

    private static MencionesDeCargo registro() {
        return new MencionesDeCargo(
                texto(raiz.resolve("plataforma/comun-pruebas/src/test/resources/seguridad/rutas-por-rol.txt")));
    }

    /** Los pares incompatibles son de permisos: una ruta que pide el cargo queda fuera de ellos. Donde hay plata no se admite. */
    private static final Set<String> SERVICIOS_DE_DINERO =
            Set.of("aportes", "nucleo-financiero", "entregas", "garantia", "inversiones", "tarifas", "erp");

    @Test
    @DisplayName("rechaza: una ruta de un servicio que mueve plata o tarifas y pide un cargo, este o no en la lista")
    void dondeHayPlataNadieEntraPorSuCargo() {
        assertThat(encontradas)
                .as("el control de funciones incompatibles (R-SEG-21) no ve una ruta que pide el cargo")
                .noneMatch(linea -> SERVICIOS_DE_DINERO.contains(linea.substring(0, linea.indexOf(' '))));
    }

    @Test
    @DisplayName("rechaza: un codigo de acceso que no se puede leer del archivo (constante que no esta en el servicio)")
    void todoCodigoSeLee() {
        assertThat(ILEGIBLES).as("escribi el codigo como texto literal").isEmpty();
    }

    @Test
    @DisplayName("rechaza: pedir roles por otro medio que no sea @Permiso (hasRole, hasAuthority, @PreAuthorize...)")
    void nadiePideRolesPorOtroMedio() {
        assertThat(POR_OTRO_MEDIO).isEmpty();
    }

    @Test
    @DisplayName("el lector ve un rol literal, uno por constante y varios alternativos, y no confunde un permiso")
    void elLectorDetecta() {
        String fuente =
                """
                class X {
                  static final String JEFE = "TESORERIA";
                  @Permiso("TESORERIA") public Object uno() { return 1; }
                  @Permiso(JEFE) public Object dos() { return 1; }
                  @Permiso("AUDITORIA_LEER") @PermisoAlternativo({"SOPORTE", "RECLAMO_VER"}) public Object tres() { return 1; }
                  @Permiso("AUDITORIA_LEER") public Object cuatro() { return 1; }
                  @Permiso(Otra.AJENA) public Object cinco() { return 1; }
                }
                """;

        Map<String, Set<String>> constantes = new HashMap<>();
        leerConstantes(fuente, constantes);
        leerConstantes("class Otra { static final String AJENA = \"SOPORTE\"; }", constantes);

        assertThat(rolesPedidos(fuente, constantes, new ArrayList<>()))
                .containsExactly("cinco SOPORTE", "dos TESORERIA", "tres SOPORTE", "uno TESORERIA");

        assertThat(rolesAMano("class Z { boolean si(Set<String> a) { return a.contains(\"TESORERIA\"); } }"))
                .containsExactly(entry("TESORERIA", 1));
        assertThat(rolesAMano("class Z { Set<String> A = Set.of(\"SOPORTE\"); boolean b = \"SOPORTE\".equals(rol); }"))
                .containsExactly(entry("SOPORTE", 2));
        assertThat(rolesAMano("class Z { @Permiso(\"TESORERIA\") public Object uno() { return \"AUDITORIA_LEER\"; } }"))
                .isEmpty();

        List<String> ilegibles = new ArrayList<>();
        rolesPedidos("class Y { @Permiso(Otra.NADIE) public Object uno() { return 1; } }", constantes, ilegibles);
        assertThat(ilegibles).containsExactly("uno Otra.NADIE");
        assertThat(OTRA_FORMA_DE_PEDIR_ROL.matcher("http.hasAnyRole(\"X\")").find())
                .isTrue();
    }

    private static String servicioDe(Path archivo) {
        return raiz.resolve("servicios").relativize(archivo).getName(0).toString();
    }

    /** Las constantes de texto del servicio por su nombre simple. Si dos clases repiten el nombre, valen los dos textos. */
    private static void leerConstantes(String fuente, Map<String, Set<String>> constantes) {
        Matcher c = CONSTANTE.matcher(sinComentarios(fuente));
        while (c.find()) {
            constantes.computeIfAbsent(c.group(1), k -> new TreeSet<>()).add(c.group(2));
        }
    }

    private static void recorrer(String servicio, Path archivo, String fuente, Map<String, Set<String>> constantes) {
        List<String> ilegibles = new ArrayList<>();
        String clase = archivo.getFileName().toString().replace(".java", "");
        rolesPedidos(fuente, constantes, ilegibles).forEach(r -> encontradas.add(servicio + " " + clase + "." + r));
        rolesAMano(fuente)
                .forEach((rol, veces) -> encontradas.add(servicio + " " + clase + " a-mano " + rol + " " + veces));
        ilegibles.forEach(i -> ILEGIBLES.add(raiz.relativize(archivo) + " " + i));
        if (OTRA_FORMA_DE_PEDIR_ROL.matcher(sinComentarios(fuente)).find()) {
            POR_OTRO_MEDIO.add(raiz.relativize(archivo).toString());
        }
    }

    /** {@code metodo ROL} por cada codigo de rol interno que pide la anotacion de un metodo. */
    private static List<String> rolesPedidos(
            String fuenteConComentarios, Map<String, Set<String>> constantes, List<String> ilegibles) {
        String fuente = sinComentarios(fuenteConComentarios);
        List<String> pedidos = new ArrayList<>();
        Matcher a = ANOTACION.matcher(fuente);
        while (a.find()) {
            Matcher m = METODO.matcher(fuente);
            String metodo = m.find(a.end()) ? m.group(1) : "?";
            String argumento = a.group(1);
            Set<String> codigos = new TreeSet<>();
            Matcher cadena = CADENA.matcher(argumento);
            while (cadena.find()) {
                codigos.add(cadena.group(1));
            }
            Matcher nombre = NOMBRE.matcher(CADENA.matcher(argumento).replaceAll(" "));
            while (nombre.find()) {
                String referencia = nombre.group();
                if ("value".equals(referencia)) {
                    continue;
                }
                Set<String> valores = constantes.get(referencia.substring(referencia.lastIndexOf('.') + 1));
                if (valores == null) {
                    ilegibles.add(metodo + " " + referencia);
                } else {
                    codigos.addAll(valores);
                }
            }
            codigos.stream().filter(rolesInternos::contains).forEach(rol -> pedidos.add(metodo + " " + rol));
        }
        Collections.sort(pedidos);
        return pedidos;
    }

    /**
     * Los codigos de rol interno escritos fuera de {@code @Permiso} y cuantas veces aparece cada uno en la clase. Cuenta
     * el texto literal: usar de nuevo una constante o una lista que ya lo tiene no suma.
     */
    private static Map<String, Integer> rolesAMano(String fuente) {
        Map<String, Integer> roles = new TreeMap<>();
        Matcher cadena =
                CADENA.matcher(ANOTACION.matcher(sinComentarios(fuente)).replaceAll(" "));
        while (cadena.find()) {
            if (rolesInternos.contains(cadena.group(1))) {
                roles.merge(cadena.group(1), 1, Integer::sum);
            }
        }
        return roles;
    }

    private static String sinComentarios(String fuente) {
        return fuente.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("(?m)(^|\\s)//.*$", " ");
    }

    private static List<Path> fuentes() {
        try (Stream<Path> todos = Files.walk(raiz.resolve("servicios"))) {
            return todos.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> p.toString().contains("/src/main/java/"))
                    // Lo generado esta solo si ya se compilo: contarlo daria un resultado en cada maquina.
                    .filter(p -> !p.toString().contains("/build/"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Set<String> rolesInternos() {
        Map<String, Object> semilla =
                new Yaml().load(texto(raiz.resolve("infra/seeders/minimos/10-roles-y-permisos.json")));
        Set<String> roles = new TreeSet<>();
        for (Object bloque : (List<Object>) semilla.get("bloques")) {
            Map<String, Object> b = (Map<String, Object>) bloque;
            if ("rol".equals(b.get("tabla"))) {
                for (Object fila : (List<Object>) b.get("filas")) {
                    String codigo = String.valueOf(((Map<String, Object>) fila).get("codigo"));
                    if (!codigo.startsWith("SERVICIO_") && !AJENOS_AL_PERSONAL.contains(codigo)) {
                        roles.add(codigo);
                    }
                }
            }
        }
        assertThat(roles).as("el catalogo de roles se leyo").hasSizeGreaterThan(20);
        return roles;
    }

    private static String texto(Path archivo) {
        try {
            return Files.readString(archivo);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
