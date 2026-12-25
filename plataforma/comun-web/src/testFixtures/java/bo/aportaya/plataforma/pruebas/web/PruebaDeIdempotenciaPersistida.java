package bo.aportaya.plataforma.pruebas.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.web.idempotencia.FiltroDeIdempotenciaPersistida;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * F1.L5.M09 · `Idempotency-Key` persistida: la prueba que recorre TODAS las mutaciones de un servicio.
 *
 * <p>Se levanta el servicio ENTERO (contexto, cadena de seguridad, filtro de plataforma y base real con el esquema
 * generado desde la boveda) y se enumeran sus rutas mutantes desde el {@code RequestMappingHandlerMapping}: una
 * mutacion nueva entra sola a la prueba, no hay lista a mano que olvidar. Por cada ruta:
 *
 * <ol>
 *   <li>misma clave y mismo cuerpo, dos veces → misma respuesta (codigo y cuerpo) y UN solo efecto;
 *   <li>misma clave con otro cuerpo → {@code 409 AP-CU00-01}, sin segundo efecto;
 *   <li>otra clave → otro efecto (la clave distingue, no bloquea la ruta);
 *   <li>otro usuario con la misma clave → no se pisan (la identidad es usuario + operacion + clave);
 *   <li>un rechazo (422) NO se guarda: el reintento con la misma clave se ejecuta (la reserva se libera).
 * </ol>
 *
 * <p><b>Doble declarado (regla 65):</b> el efecto lo cuenta {@link ControladorDobladoDeIdempotencia}, un filtro de prueba que
 * contesta en lugar del controlador. Lo que esta prueba demuestra es el MECANISMO sobre CADA ruta real del servicio
 * y la tabla real de SU esquema; lo que cada caso de uso hace con su dominio lo prueban sus propias pruebas de
 * integracion (CU&lt;NN&gt;IdempotenciaTest y los E2E). El doble escribe una fila REAL en el outbox
 * ({@code evento_dominio}) del esquema del servicio, y eso es lo que se cuenta: «un solo efecto» es una sola fila.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
public abstract class PruebaDeIdempotenciaPersistida {

    protected static final String CABECERA = FiltroDeIdempotenciaPersistida.CABECERA;
    private static final MediaType JSON = MediaType.APPLICATION_JSON;

    @DynamicPropertySource
    static void baseReal(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("DOCUMENTO_HUELLA_CLAVE", () -> "");
        registro.add("aportaya.idempotencia.persistida", () -> "true");
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping rutas;

    /** El esquema del servicio (donde vive su {@code respuesta_idempotente}). */
    protected abstract String esquema();

    @BeforeEach
    void limpiar() {
        ControladorDobladoDeIdempotencia.EFECTOS.set(0);
        ControladorDobladoDeIdempotencia.POR_RUTA.clear();
        jdbc.execute("DELETE FROM %s.respuesta_idempotente".formatted(esquema()));
        jdbc.execute("DELETE FROM %s.evento_dominio WHERE tipo = 'prueba.idempotencia'".formatted(esquema()));
    }

    /** Las rutas mutantes REALES del servicio, con sus variables resueltas. */
    protected List<String> mutaciones() {
        List<String> salida = new ArrayList<>();
        rutas.getHandlerMethods().keySet().forEach(info -> {
            if (info.getPathPatternsCondition() == null) {
                return;
            }
            for (var metodo : info.getMethodsCondition().getMethods()) {
                if (metodo == org.springframework.web.bind.annotation.RequestMethod.GET
                        || metodo == org.springframework.web.bind.annotation.RequestMethod.HEAD
                        || metodo == org.springframework.web.bind.annotation.RequestMethod.OPTIONS) {
                    continue;
                }
                for (String patron : info.getPathPatternsCondition().getPatternValues()) {
                    if (patron.startsWith("/actuator") || patron.equals("/error")) {
                        continue;
                    }
                    salida.add(metodo.name() + " "
                            + patron.replaceAll("\\{[^/}]+}", "aaaaaaaa-0000-4000-8000-0000000000aa"));
                }
            }
        });
        return salida.stream().distinct().sorted().toList();
    }

    protected MvcResult llamar(String ruta, String clave, String cuerpo, UUID usuario) throws Exception {
        String[] partes = ruta.split(" ", 2);
        return mvc.perform(request(HttpMethod.valueOf(partes[0]), partes[1])
                        .with(Sesiones.de(usuario, "PARTICIPANTE", "X"))
                        .header(CABECERA, clave)
                        .header("X-Doble", "true")
                        .contentType(JSON)
                        .content(cuerpo))
                .andReturn();
    }

    @Test
    @DisplayName("el servicio tiene mutaciones y TODAS pasan por la clave persistida")
    void todasLasMutacionesSeRecorren() throws Exception {
        List<String> todas = mutaciones();
        assertThat(todas).as("mutaciones reales del servicio").isNotEmpty();
        List<String> fallos = new ArrayList<>();
        for (String ruta : todas) {
            try {
                recorrer(ruta);
            } catch (AssertionError | RuntimeException e) {
                fallos.add(ruta + " -> " + e.getMessage());
            }
        }
        assertThat(fallos)
                .as("rutas que no cumplen el contrato de idempotencia")
                .isEmpty();
    }

    private int eventosDePrueba() {
        return jdbc.queryForObject(
                "SELECT count(*) FROM %s.evento_dominio WHERE tipo = 'prueba.idempotencia'".formatted(esquema()),
                Integer.class);
    }

    private void recorrer(String ruta) throws Exception {
        String clave = "k-" + UUID.randomUUID();
        int antes = ControladorDobladoDeIdempotencia.EFECTOS.get();

        MvcResult primera = llamar(ruta, clave, "{\"n\":1}", Sesiones.USUARIO);
        assertThat(primera.getResponse().getStatus()).as("primera").isEqualTo(201);
        assertThat(primera.getResponse().getHeader(FiltroDeIdempotenciaPersistida.CABECERA_REPETIDA))
                .isNull();

        MvcResult segunda = llamar(ruta, clave, "{\"n\":1}", Sesiones.USUARIO);
        assertThat(segunda.getResponse().getStatus()).as("repeticion").isEqualTo(201);
        // jsonb normaliza los espacios: la respuesta repetida es el MISMO JSON, no necesariamente los mismos bytes.
        assertThat(new com.fasterxml.jackson.databind.ObjectMapper()
                        .readTree(segunda.getResponse().getContentAsString()))
                .as("mismo cuerpo")
                .isEqualTo(new com.fasterxml.jackson.databind.ObjectMapper()
                        .readTree(primera.getResponse().getContentAsString()));
        assertThat(segunda.getResponse().getHeader(FiltroDeIdempotenciaPersistida.CABECERA_REPETIDA))
                .isEqualTo("true");
        assertThat(ControladorDobladoDeIdempotencia.EFECTOS.get() - antes)
                .as("un solo efecto")
                .isEqualTo(1);
        assertThat(eventosDePrueba())
                .as("una sola fila de outbox tras dos llamadas con la misma clave")
                .isEqualTo(antes + 1);

        MvcResult otroCuerpo = llamar(ruta, clave, "{\"n\":2}", Sesiones.USUARIO);
        assertThat(otroCuerpo.getResponse().getStatus()).as("otro cuerpo").isEqualTo(409);
        assertThat(otroCuerpo.getResponse().getContentAsString()).contains("AP-CU00-01");
        assertThat(ControladorDobladoDeIdempotencia.EFECTOS.get() - antes)
                .as("sin segundo efecto")
                .isEqualTo(1);

        MvcResult otraClave = llamar(ruta, clave + "-b", "{\"n\":1}", Sesiones.USUARIO);
        assertThat(otraClave.getResponse().getStatus()).isEqualTo(201);
        MvcResult otroUsuario = llamar(ruta, clave, "{\"n\":1}", Sesiones.OTRO_USUARIO);
        assertThat(otroUsuario.getResponse().getStatus())
                .as("otro usuario no se pisa")
                .isEqualTo(201);
        assertThat(ControladorDobladoDeIdempotencia.EFECTOS.get() - antes)
                .as("tres efectos distintos")
                .isEqualTo(3);
        assertThat(eventosDePrueba()).as("tres filas de outbox, una por efecto").isEqualTo(antes + 3);

        String claveRechazada = "r-" + UUID.randomUUID();
        MvcResult rechazo = llamar(ruta, claveRechazada, "{\"x\":\"rechazar\"}", Sesiones.USUARIO);
        MvcResult reintento = llamar(ruta, claveRechazada, "{\"x\":\"rechazar\"}", Sesiones.USUARIO);
        assertThat(rechazo.getResponse().getStatus()).isEqualTo(422);
        assertThat(reintento.getResponse().getStatus())
                .as("el rechazo no se repite: se ejecuta de nuevo")
                .isEqualTo(422);
        assertThat(reintento.getResponse().getHeader(FiltroDeIdempotenciaPersistida.CABECERA_REPETIDA))
                .isNull();
        assertThat(ControladorDobladoDeIdempotencia.POR_RUTA.get(ruta).get())
                .as("el doble vio ambas llamadas rechazadas")
                .isGreaterThanOrEqualTo(2);
    }

    @Test
    @DisplayName("la respuesta queda guardada en la tabla del esquema del servicio, con la huella y la vigencia")
    void laFilaExisteEnElEsquemaDelServicio() throws Exception {
        String ruta = mutaciones().get(0);
        String clave = "fila-" + UUID.randomUUID();
        llamar(ruta, clave, "{\"n\":1}", Sesiones.USUARIO);
        Map<String, Object> fila = jdbc.queryForMap(
                """
                SELECT codigo_http, length(hash_solicitud) AS largo, expira_en > registrada_en AS vigente,
                       cuerpo_respuesta::text AS cuerpo
                  FROM %s.respuesta_idempotente WHERE clave_idempotencia = ?
                """
                        .formatted(esquema()),
                clave);
        assertThat(((Number) fila.get("codigo_http")).intValue()).isEqualTo(201);
        assertThat(((Number) fila.get("largo")).intValue()).isEqualTo(64);
        assertThat(fila.get("vigente")).isEqualTo(true);
        assertThat(String.valueOf(fila.get("cuerpo"))).contains("efecto");
    }

    @Test
    @DisplayName("dos peticiones simultaneas con la misma clave: un solo efecto, la otra espera o repite")
    void simultaneasConLaMismaClave() throws Exception {
        String ruta = mutaciones().get(0);
        String clave = "sim-" + UUID.randomUUID();
        int hilos = 6;
        var pool = java.util.concurrent.Executors.newFixedThreadPool(hilos);
        var arranque = new java.util.concurrent.CountDownLatch(1);
        List<java.util.concurrent.Future<Integer>> futuros = new ArrayList<>();
        for (int i = 0; i < hilos; i++) {
            futuros.add(pool.submit(() -> {
                arranque.await();
                return llamar(ruta, clave, "{\"n\":1}", Sesiones.USUARIO)
                        .getResponse()
                        .getStatus();
            }));
        }
        arranque.countDown();
        List<Integer> codigos = new ArrayList<>();
        for (var f : futuros) {
            codigos.add(f.get());
        }
        pool.shutdown();
        assertThat(ControladorDobladoDeIdempotencia.EFECTOS.get())
                .as("un solo efecto aunque lleguen %d a la vez", hilos)
                .isEqualTo(1);
        assertThat(eventosDePrueba()).as("una sola fila de outbox").isEqualTo(1);
        assertThat(codigos)
                .as("cada una fue 201 (la primera o su repeticion) o 409 (en proceso)")
                .allMatch(c -> c == 201 || c == 409);
        assertThat(codigos).contains(201);
    }

    @Test
    @DisplayName("sin Idempotency-Key la mutacion corre como siempre (la clave la exige el contrato, no este filtro)")
    void sinClaveNoSeToca() throws Exception {
        String ruta = mutaciones().get(0);
        String[] partes = ruta.split(" ", 2);
        var respuesta = mvc.perform(request(HttpMethod.valueOf(partes[0]), partes[1])
                        .with(Sesiones.de(Sesiones.USUARIO, "PARTICIPANTE", "X"))
                        .header("X-Doble", "true")
                        .contentType(JSON)
                        .content("{\"n\":1}"))
                .andReturn();
        assertThat(respuesta.getResponse().getStatus()).isEqualTo(201);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM %s.respuesta_idempotente".formatted(esquema()), Integer.class))
                .isZero();
    }
}
