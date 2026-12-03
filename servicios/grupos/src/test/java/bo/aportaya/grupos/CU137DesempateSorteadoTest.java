package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.dominio.DesempateSorteado;
import bo.aportaya.grupos.dominio.SnapshotDeSorteo;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-137 · ADR-059 · Decision P-19 (Pablo, 2026-12-02): entre quienes NO tienen historial el orden sale del sorteo
 * verificable que el inicio deja revelado en {@code grupos.sorteo_turnos} + {@code grupos.snapshot_sorteo} (el mismo
 * protocolo de CU-60/CU-61). Contra PostgreSQL real con el rol de produccion; {@code transparencia} es el DOBLE
 * declarado {@link DobleDeCalificaciones} (por omision, todos sin historial). Niveles: correcto (nadie con historial),
 * limite (uno solo sin historial, todos con historial, mezcla), invalido (semilla manipulada o ausente) y
 * reproducibilidad desde el paquete publicado solamente. Datos sinteticos.
 */
class CU137DesempateSorteadoTest extends BaseDeCU137 {

    @Test
    @DisplayName("Dado un grupo donde nadie tiene historial · Cuando el organizador lo inicia · "
            + "Entonces el orden es el del sorteo revelado y cualquiera lo recomputa con lo publicado")
    void nadieConHistorialSigueElSorteo() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        // Fechas de ingreso en el orden de los cupos: si mandara la fecha, el organizador (cupo 1) cobraria primero.
        for (int n = 1; n <= 4; n++) ingresoDe(grupo, n, "2026-11-0" + n + "T10:00:00Z");

        iniciarConRolReal(grupo, UUID.randomUUID());

        Publicado p = publicado(grupo);
        assertThat(p.estado()).isEqualTo("REVELADO");
        assertThat(p.algoritmo()).isEqualTo(DesempateSorteado.ALGORITMO);
        assertThat(p.semilla()).isNotBlank().isEqualTo(p.semillaSellada());
        // Reproducible desde el paquete: el snapshot hashea a la entropia comprometida y la semilla rehace todo.
        assertThat(p.entropias()).containsExactly("snapshot:" + p.hashSnapshot());
        assertThat(sha256(p.roster() + "\n--\n" + p.periodos() + "\n--\n" + p.reglas()))
                .isEqualTo(p.hashSnapshot());
        assertThat(DesempateSorteado.verifica(
                        p.semilla(), p.entropias(), p.hashComprometido(), p.cuposPorNumero(), p.resultado()))
                .isTrue();
        // Todos sin historial: el orden de cobro ES la permutacion, y el organizador va donde el sorteo lo puso.
        assertThat(ordenDeCobro(grupo)).containsExactlyElementsOf(usuariosEn(p.resultado()));
        int turnoDelOrganizador = ordenDeCobro(grupo).indexOf(organizador + ":REPUTACION") + 1;
        assertThat(turnoDelOrganizador).isEqualTo(p.resultado().indexOf(cupoDe(grupo, 1)) + 1);
        assertThat(u).contains(organizador);
    }

    @Test
    @DisplayName("Dado el sorteo de desempate publicado · Cuando se verifica con la semilla cambiada o sin semilla · "
            + "Entonces el compromiso no cierra")
    void semillaManipuladaOAusenteNoVerifica() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        listoParaIniciar(grupo);
        iniciarConRolReal(grupo, UUID.randomUUID());
        Publicado p = publicado(grupo);

        assertThat(DesempateSorteado.verifica(
                        p.semilla() + "x", p.entropias(), p.hashComprometido(), p.cuposPorNumero(), p.resultado()))
                .isFalse();
        assertThat(DesempateSorteado.verifica(
                        "", p.entropias(), p.hashComprometido(), p.cuposPorNumero(), p.resultado()))
                .isFalse();
        // Otro plantel (un snapshot alterado) tampoco cierra con la semilla verdadera.
        assertThat(DesempateSorteado.verifica(
                        p.semilla(),
                        List.of("snapshot:" + "0".repeat(64)),
                        p.hashComprometido(),
                        p.cuposPorNumero(),
                        p.resultado()))
                .isFalse();
    }

    @Test
    @DisplayName("Dado dos integrantes con historial y dos sin historial · Cuando se inicia el grupo · "
            + "Entonces primero los de historial por puntaje y despues los otros en el orden del sorteo")
    void mezclaConYSinHistorial() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        calificaciones.conPuntaje(u.get(3), "410.00").conPuntaje(u.get(1), "620.00");

        iniciarConRolReal(grupo, UUID.randomUUID());

        List<String> orden = ordenDeCobro(grupo);
        assertThat(orden.subList(0, 2)).containsExactlyElementsOf(enOrden("REPUTACION", u.get(1), u.get(3)));
        // Entre el organizador (cupo 1) y el cupo 3 manda la posicion en la permutacion publicada.
        List<UUID> permutacion = publicado(grupo).resultado();
        List<UUID> sinHistorialEnElSorteo = permutacion.stream()
                .filter(c -> c.equals(cupoDe(grupo, 1)) || c.equals(cupoDe(grupo, 3)))
                .toList();
        assertThat(orden.subList(2, 4)).containsExactlyElementsOf(usuariosEn(sinHistorialEnElSorteo));
    }

    @Test
    @DisplayName("Dado un solo integrante sin historial · Cuando se inicia el grupo · Entonces cobra al final")
    void unoSoloSinHistorial() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        calificaciones
                .conPuntaje(u.get(0), "500.00")
                .conPuntaje(u.get(1), "700.00")
                .conPuntaje(u.get(3), "600.00");

        iniciarConRolReal(grupo, UUID.randomUUID());

        assertThat(ordenDeCobro(grupo))
                .containsExactlyElementsOf(enOrden("REPUTACION", u.get(1), u.get(3), u.get(0), u.get(2)));
        assertThat(publicado(grupo).estado()).isEqualTo("REVELADO");
    }

    @Test
    @DisplayName("Dado que todos tienen historial con puntajes distintos · Cuando se inicia el grupo · "
            + "Entonces el sorteo queda publicado pero el orden es el del puntaje")
    void todosConHistorial() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        calificaciones
                .conPuntaje(u.get(0), "100.00")
                .conPuntaje(u.get(1), "400.00")
                .conPuntaje(u.get(2), "300.00")
                .conPuntaje(u.get(3), "200.00");

        iniciarConRolReal(grupo, UUID.randomUUID());

        assertThat(ordenDeCobro(grupo))
                .containsExactlyElementsOf(enOrden("REPUTACION", u.get(1), u.get(2), u.get(3), u.get(0)));
        assertThat(contar("SELECT count(*) FROM grupos.sorteo_turnos WHERE grupo_id = ?", grupo))
                .isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM grupos.snapshot_sorteo WHERE grupo_id = ?", grupo))
                .isEqualTo(1);
        // B-56: el evento del inicio lleva, por turno, el usuario del titular (pacto v2 con entregas).
        assertThat(contar(
                        """
                        SELECT count(*) FROM grupos.evento_dominio e, jsonb_array_elements(e.payload -> 'turnos') t
                          JOIN grupos.cupo cu ON cu.id = (t ->> 'cupoId')::uuid
                          JOIN grupos.participante pa ON pa.id = cu.participante_id
                         WHERE e.agregado_id = ? AND e.tipo = 'grupos.turnos_asignados'
                           AND (t ->> 'titularUsuarioId')::uuid = pa.usuario_id
                        """,
                        grupo))
                .isEqualTo(4);
    }

    @Test
    @DisplayName("rechaza por R-GRP-18: el snapshot del sorteo de desempate no se reescribe ni se borra (la base)")
    void snapshotInmutable() {
        // Portado de CU60SnapshotTest (EJEC11 H9: CU60Sortear se quito; la invariante protege ahora el sorteo de P-19).
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        listoParaIniciar(grupo);
        iniciarConRolReal(grupo, UUID.randomUUID());
        UUID sorteo = dsl.fetchOne("SELECT id FROM grupos.sorteo_turnos WHERE grupo_id = ?", grupo)
                .get(0, UUID.class);

        assertThat(rechazaLaBase("UPDATE grupos.snapshot_sorteo SET roster = 'otro' WHERE sorteo_id = ?", sorteo))
                .isNotBlank();
        assertThat(rechazaLaBase("DELETE FROM grupos.snapshot_sorteo WHERE sorteo_id = ?", sorteo))
                .isNotBlank();
        assertThat(contar("SELECT count(*) FROM grupos.snapshot_sorteo WHERE sorteo_id = ?", sorteo))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un grupo iniciado con integrantes sin historial · Cuando se pide el paquete publico del sorteo · "
                    + "Entonces el verificador de CU-61 lo recomputa y el paquete no trae puntajes")
    void elPaqueteDeCu61LoVerifica() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        calificaciones.conPuntaje(u.get(2), "512.75");
        iniciarConRolReal(grupo, UUID.randomUUID());
        UUID sorteo = dsl.fetchOne("SELECT id FROM grupos.sorteo_turnos WHERE grupo_id = ?", grupo)
                .get(0, UUID.class);

        var paquete = new bo.aportaya.grupos.infraestructura.ConsultasRepositorio()
                .paqueteDelSorteo(dsl, sorteo)
                .orElseThrow();

        // Lo mismo que hace transparencia (CU61VerificarSorteo) con el paquete: el mismo atomo, sin acceso a la base.
        assertThat(bo.aportaya.plataforma.dominio.SorteoVerificable.verificarCompromiso(
                        paquete.semillaRevelada(), paquete.entropias(), paquete.hashComprometido()))
                .isTrue();
        assertThat(bo.aportaya.plataforma.dominio.SorteoVerificable.barajarDeterminista(
                        paquete.semillaRevelada(), paquete.cuposEnOrdenOriginal()))
                .isEqualTo(paquete.ordenPublicado());
        assertThat(paquete.cuposEnOrdenOriginal()).containsExactly("1", "2", "3", "4");
        // La entropia es "snapshot:<sha256 hex>": el puntaje se busca fuera de los digests (un hash con "512" la
        // tumbaba al azar, ~1,5 % de las corridas).
        assertThat(sinIdsAleatorios(String.join("|", paquete.entropias()) + paquete.ordenPublicado()))
                .doesNotContain("512");
    }

    /**
     * Un UUID canonico o un digest hexadecimal (32 o mas): identificadores aleatorios que no transportan un puntaje,
     * pero cuyos digitos pueden coincidir con uno corto ("512") y volver flaky un {@code doesNotContain}.
     */
    private static final Pattern ID_ALEATORIO = Pattern.compile(
            "\\b(?:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}|[0-9a-fA-F]{32,})\\b");

    /** El texto con cada id aleatorio reemplazado por {@code <id>}: lo que queda es todo lo que podria traer un puntaje. */
    static String sinIdsAleatorios(String texto) {
        return ID_ALEATORIO.matcher(texto).replaceAll("<id>");
    }

    @Test
    @DisplayName("causa del flaky · un digest con los digitos del puntaje tumbaba el doesNotContain crudo; la asercion"
            + " nueva lo tolera y sigue fallando si el puntaje aparece en el paquete")
    void laAsercionDistingueUnDigestDeUnPuntaje() {
        // El paquete tal como se publica, con un digest FIJO que trae "512" (la forma real: "snapshot:" + 64 hex).
        String publicado = "snapshot:" + "0f3a5129".repeat(8) + "[3, 1, 4, 2]";

        // La version vieja: falla sin que haya puntaje (falso positivo, el rojo al azar del CI).
        assertThatThrownBy(() -> assertThat(publicado).doesNotContain("512")).isInstanceOf(AssertionError.class);

        // La nueva: sin puntaje, verde.
        assertThat(sinIdsAleatorios(publicado)).doesNotContain("512");

        // La nueva SI falla si el puntaje se filtra, en cualquier forma que no sea un digest.
        for (String filtrado : List.of(
                publicado.replace("[", "|puntaje:512.75["),
                publicado.replace("[", "|512.75["),
                publicado.replace("[", "|51275["),
                publicado.replace("[3,", "[512,"))) {
            assertThatThrownBy(() -> assertThat(sinIdsAleatorios(filtrado)).doesNotContain("512"))
                    .as(filtrado)
                    .isInstanceOf(AssertionError.class);
        }
    }

    // ---- el paquete publicado, leido como lo leeria quien verifica desde afuera ----

    private record Publicado(
            String estado,
            String algoritmo,
            String semilla,
            String hashComprometido,
            List<String> entropias,
            List<UUID> resultado,
            String roster,
            String periodos,
            String reglas,
            String hashSnapshot,
            String semillaSellada) {

        List<UUID> cuposPorNumero() {
            return SnapshotDeSorteo.leerRoster(roster).stream()
                    .map(SnapshotDeSorteo.CupoCongelado::cupoId)
                    .toList();
        }
    }

    private Publicado publicado(UUID grupo) {
        var s = dsl.fetchOne(
                """
                SELECT st.id, st.estado, st.algoritmo, st.semilla_publica, st.hash_semilla_previo,
                       ss.roster, ss.periodos, ss.reglas, ss.hash_snapshot, ss.semilla_sellada
                  FROM grupos.sorteo_turnos st JOIN grupos.snapshot_sorteo ss ON ss.sorteo_id = st.id
                 WHERE st.grupo_id = ?
                """,
                grupo);
        UUID sorteo = s.get("id", UUID.class);
        List<String> entropias = dsl.fetch(
                        """
                        SELECT e FROM grupos.sorteo_turnos st,
                               jsonb_array_elements_text(st.aportes_entropia) WITH ORDINALITY AS x(e, i)
                         WHERE st.id = ? ORDER BY i
                        """,
                        sorteo)
                .map(r -> r.get(0, String.class));
        List<UUID> resultado = dsl.fetch(
                        """
                        SELECT c FROM grupos.sorteo_turnos st,
                               jsonb_array_elements_text(st.resultado) WITH ORDINALITY AS x(c, i)
                         WHERE st.id = ? ORDER BY i
                        """,
                        sorteo)
                .map(r -> UUID.fromString(r.get(0, String.class)));
        return new Publicado(
                s.get("estado", String.class),
                s.get("algoritmo", String.class),
                s.get("semilla_publica", String.class),
                s.get("hash_semilla_previo", String.class),
                entropias,
                resultado,
                s.get("roster", String.class),
                s.get("periodos", String.class),
                s.get("reglas", String.class),
                s.get("hash_snapshot", String.class),
                s.get("semilla_sellada", String.class));
    }

    private UUID cupoDe(UUID grupo, int numero) {
        return dsl.fetchOne("SELECT id FROM grupos.cupo WHERE grupo_id = ? AND numero = ?", grupo, (short) numero)
                .get(0, UUID.class);
    }

    private List<String> usuariosEn(List<UUID> cupos) {
        return cupos.stream()
                .map(c -> dsl.fetchOne(
                                        """
                                SELECT p.usuario_id FROM grupos.cupo c JOIN grupos.participante p ON p.id = c.participante_id
                                 WHERE c.id = ?
                                """,
                                        c)
                                .get(0, UUID.class)
                        + ":REPUTACION")
                .toList();
    }

    private static String sha256(String texto) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
