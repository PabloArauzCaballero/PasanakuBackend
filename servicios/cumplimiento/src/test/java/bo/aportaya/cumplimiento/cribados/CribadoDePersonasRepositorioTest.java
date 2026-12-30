package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.aplicacion.CribarPersonas;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas.ListasNoDisponibles;
import bo.aportaya.cumplimiento.cribados.dominio.FuentesDelCribado.NoDisponible;
import bo.aportaya.cumplimiento.cribados.infraestructura.ConsumidorDeVerificacionesKafka;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasDoble;
import bo.aportaya.cumplimiento.cribados.infraestructura.PersonasPorCribarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 125 · el cribado de las personas contra la base real y dobles declarados de identidad y kyc. */
class CribadoDePersonasRepositorioTest extends BaseDeCribados {

    private static final String LISTA = "Persona Sintetica Listada|1234567 LP|1990-02-03";
    private static final LocalDate NACIO = LocalDate.of(1990, 2, 3);

    private DoblesDelCribado fuentes;
    private String version;

    @BeforeEach
    void limpio() {
        fuentes = new DoblesDelCribado();
        version = "P-" + UUID.randomUUID();
        // Las de otras pruebas no estan en este doble de identidad: quedarian esperando para siempre.
        dslFixtura.execute("DELETE FROM cumplimiento.persona_por_cribar");
    }

    private CribarPersonas personas(String version, String registros, int porTanda, int tandas) {
        return new CribarPersonas(
                new Datos(dslServicio),
                transaccion,
                new CribadosRepositorio(),
                new PersonasPorCribarRepositorio(),
                freno,
                frenos,
                bitacora,
                control,
                new FuenteDeListasDoble(true, version, registros, ""),
                fuentes,
                fuentes,
                Reloj.delSistema(),
                "clave-sintetica-de-treinta-y-dos-o-mas",
                CriteriosSinteticos.CRIBADO,
                porTanda,
                tandas);
    }

    private CribarPersonas personas() {
        return personas(version, LISTA, 200, 50);
    }

    private UUID persona(String nombre, String documento, LocalDate nacimiento) {
        UUID id = usuario();
        fuentes.persona(id, nombre, documento, nacimiento);
        return id;
    }

    private static boolean aprobar(UUID usuario, UUID verificacion, String decision) {
        return new ConsumidorDeVerificacionesKafka(
                        new Datos(dslServicio),
                        transaccion,
                        new PersonasPorCribarRepositorio(),
                        freno,
                        control,
                        Reloj.delSistema())
                .procesar(
                        UUID.randomUUID(),
                        java.time.Instant.now(),
                        """
                        {"decision":"%s","nivelKyc":"BASICO","resueltaEn":"2026-12-25T12:00:00Z","revisadaPor":"%s",
                         "usuarioId":"%s","verificacionId":"%s"}
                        """
                                .formatted(decision, UUID.randomUUID(), usuario, verificacion));
    }

    /** resultado, fuerza y si se comparo el documento, por persona. */
    private static List<String> cribados(UUID persona) {
        return dslFixtura
                .fetch(
                        """
                        SELECT resultado || ' ' || COALESCE(fuerza, '-') || ' ' || documento_comparado
                          FROM cumplimiento.cribado_contraparte
                         WHERE usuario_id = ? AND tipo_contraparte = 'PERSONA_NATURAL' ORDER BY creado_en, 1
                        """,
                        persona)
                .getValues(0, String.class);
    }

    private static int enEspera(UUID persona) {
        return dslFixtura
                .fetchOne(
                        "SELECT count(*)::int FROM cumplimiento.persona_por_cribar WHERE usuario_id = ? AND cribada_en IS NULL",
                        persona)
                .get(0, Integer.class);
    }

    @Test
    @DisplayName("correcto: al aprobarse la identidad se criba una vez, aunque el aviso se repita; una rechazada no")
    void alta() {
        UUID limpia = persona("Otra Persona Distinta", "7654321 LP", NACIO);
        UUID listada = persona("Persona Sintética Listada", "1.234.567", null);
        UUID rechazada = persona("Persona Sintetica Listada", "1234567 LP", null);
        UUID verificacion = UUID.randomUUID();
        assertThat(aprobar(limpia, UUID.randomUUID(), "APROBADA")).isTrue();
        assertThat(aprobar(listada, verificacion, "APROBADA")).isTrue();
        assertThat(aprobar(listada, verificacion, "APROBADA")).as("repetido").isFalse();
        assertThat(aprobar(rechazada, UUID.randomUUID(), "RECHAZADA")).isFalse();

        assertThat(personas().pedidas()).isEqualTo(2);
        assertThat(personas().pedidas()).isZero();
        assertThat(cribados(limpia)).containsExactly("SIN_COINCIDENCIA - true");
        assertThat(cribados(listada)).containsExactly("COINCIDENCIA_POTENCIAL FUERTE true");
        assertThat(cribados(rechazada)).isEmpty();
    }

    @Test
    @DisplayName("limite: sin documento comparable se compara nombre y fecha, y queda dicho que falta el documento")
    void documentoSinComparar() {
        UUID limpia = persona("Otra Persona Distinta", null, null);
        UUID porFecha = persona("Persona Sintetica Listada", null, NACIO);
        Stream.of(limpia, porFecha).forEach(p -> aprobar(p, UUID.randomUUID(), "APROBADA"));
        personas().pedidas();
        assertThat(cribados(limpia)).containsExactly("SIN_COINCIDENCIA - false");
        assertThat(cribados(porFecha)).containsExactly("COINCIDENCIA_POTENCIAL FUERTE false");

        // Vuelve a cargar su documento: la verificacion nueva la criba otra vez, ahora con el.
        fuentes.persona(limpia, "Otra Persona Distinta", "1234567 SC", null);
        aprobar(limpia, UUID.randomUUID(), "APROBADA");
        personas().pedidas();
        assertThat(cribados(limpia))
                .containsExactly("SIN_COINCIDENCIA - false", "COINCIDENCIA_POTENCIAL A_REVISAR true");
    }

    @Test
    @DisplayName("invalido: con las listas, identidad o kyc caidos sigue en espera y sin cribado; al volver se criba")
    void fuentesCaidas() {
        UUID persona = persona("Otra Persona Distinta", "7654321 LP", null);
        aprobar(persona, UUID.randomUUID(), "APROBADA");

        var sinListas = new CribarPersonas(
                new Datos(dslServicio),
                transaccion,
                new CribadosRepositorio(),
                new PersonasPorCribarRepositorio(),
                freno,
                frenos,
                bitacora,
                control,
                new FuenteDeListasDoble(false, version, LISTA, ""),
                fuentes,
                fuentes,
                Reloj.delSistema(),
                "clave-sintetica-de-treinta-y-dos-o-mas",
                CriteriosSinteticos.CRIBADO,
                200,
                50);
        assertThatThrownBy(sinListas::pedidas).isInstanceOf(ListasNoDisponibles.class);
        fuentes.identidadCaida = true;
        assertThatThrownBy(() -> personas().pedidas()).isInstanceOf(NoDisponible.class);
        fuentes.identidadCaida = false;
        fuentes.kycCaido = true;
        assertThatThrownBy(() -> personas().pedidas()).isInstanceOf(NoDisponible.class);
        assertThatThrownBy(() -> personas().todas()).isInstanceOf(NoDisponible.class);
        assertThat(cribados(persona)).isEmpty();
        assertThat(enEspera(persona)).isEqualTo(1);

        fuentes.kycCaido = false;
        assertThat(personas().pedidas()).isEqualTo(1);
        assertThat(cribados(persona)).hasSize(1);
        assertThat(enEspera(persona)).isZero();
    }

    @Test
    @DisplayName("limite: una persona que identidad no conoce sigue en espera y no frena a las demas")
    void sinCuenta() {
        UUID fantasma = usuario();
        UUID otra = persona("Otra Persona Distinta", "7654321 LP", null);
        aprobar(fantasma, UUID.randomUUID(), "APROBADA");
        aprobar(otra, UUID.randomUUID(), "APROBADA");
        assertThat(personas(version, LISTA, 1, 50).pedidas()).isEqualTo(1);
        assertThat(cribados(otra)).hasSize(1);
        assertThat(cribados(fantasma)).isEmpty();
        assertThat(enEspera(fantasma)).isEqualTo(1);
    }

    @Test
    @DisplayName("correcto: una lista nueva criba a todos de a tandas, retoma donde quedo y corre una sola vez")
    void listaNueva() {
        List<UUID> todas = Stream.generate(() -> persona("Otra Persona Distinta", "7654321 LP", null))
                .limit(5)
                .toList();
        UUID listada = persona("Persona Sintetica Listada", "1234567 LP", null);
        // Dos tandas de dos por corrida: la primera se corta por el tope y la segunda retoma.
        assertThat(personas(version, LISTA, 2, 2).todas()).isEqualTo(4);
        assertThat(recorrido()).isEqualTo("4 a medias");
        assertThat(personas(version, LISTA, 2, 2).todas()).isEqualTo(2);
        assertThat(recorrido()).isEqualTo("6 terminado");
        assertThat(personas(version, LISTA, 2, 2).todas()).isZero();
        assertThat(todas).allSatisfy(p -> assertThat(cribados(p)).containsExactly("SIN_COINCIDENCIA - true"));
        assertThat(cribados(listada)).containsExactly("COINCIDENCIA_POTENCIAL FUERTE true");
    }

    @Test
    @DisplayName("limite: quien ya se cribo en el alta con esa version no se repite en el recorrido")
    void yaCribada() {
        UUID persona = persona("Persona Sintetica Listada", "1234567 LP", null);
        aprobar(persona, UUID.randomUUID(), "APROBADA");
        personas().pedidas();
        personas().todas();
        assertThat(cribados(persona)).hasSize(1);
        // Y con la version siguiente, si.
        personas("Q-" + UUID.randomUUID(), LISTA, 200, 50).todas();
        assertThat(cribados(persona)).hasSize(2);
    }

    @Test
    @DisplayName("concurrencia: dos recorridos a la vez dejan un cribado por persona y el avance exacto")
    void dosALaVez() throws Exception {
        List<UUID> todas = Stream.generate(() -> persona("Otra Persona Distinta", "7654321 LP", null))
                .limit(20)
                .toList();
        var barrera = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var tareas = Stream.of(1, 2)
                    .map(i -> hilos.submit(() -> {
                        barrera.await();
                        return personas(version, LISTA, 3, 50).todas();
                    }))
                    .toList();
            for (var tarea : tareas) {
                assertThat(tarea.get()).isNotNull();
            }
        }
        while (personas(version, LISTA, 3, 50).todas() > 0) {
            // si las dos se cruzaron, la que quedo termina
        }
        assertThat(recorrido()).isEqualTo("20 terminado");
        assertThat(todas).allSatisfy(p -> assertThat(cribados(p)).hasSize(1));
    }

    @Test
    @DisplayName("rechaza un aviso ilegible o sin decision")
    void avisoIlegible() {
        var oyente = new ConsumidorDeVerificacionesKafka(
                new Datos(dslServicio),
                transaccion,
                new PersonasPorCribarRepositorio(),
                freno,
                control,
                Reloj.delSistema());
        for (String malo : List.of("no es json", "{}", "{\"decision\":\"APROBADA\",\"usuarioId\":\"x\"}")) {
            assertThatThrownBy(() -> oyente.procesar(UUID.randomUUID(), java.time.Instant.now(), malo))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    private String recorrido() {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT personas || CASE WHEN terminado_en IS NULL THEN ' a medias' ELSE ' terminado' END
                          FROM cumplimiento.recorrido_de_lista WHERE versiones_listas = ?
                        """,
                        version)
                .get(0, String.class);
    }
}
