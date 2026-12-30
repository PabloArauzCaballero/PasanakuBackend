package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143DecidirCoincidencia;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ResolverCribado.Conflicto;
import bo.aportaya.cumplimiento.cribados.aplicacion.CribarPersonas;
import bo.aportaya.cumplimiento.cribados.aplicacion.FrenoDeSalidas;
import bo.aportaya.cumplimiento.cribados.dominio.ParticipacionEnExpediente.Respuesta;
import bo.aportaya.cumplimiento.cribados.infraestructura.ConsumidorDeVerificacionesKafka;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasDoble;
import bo.aportaya.cumplimiento.cribados.infraestructura.PersonasPorCribarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 125 · quien no puede sacar dinero, el aviso que sale y las dos personas que hacen falta para devolverlo. */
class FrenoDeSalidasRepositorioTest extends BaseDeCribados {

    private static final String LISTA = "Persona Sintetica Listada|1234567 LP";

    private DoblesDelCribado fuentes;

    @BeforeEach
    void limpio() {
        fuentes = new DoblesDelCribado();
        dslFixtura.execute("DELETE FROM cumplimiento.persona_por_cribar");
    }

    private CribarPersonas cribado(String registros) {
        return cribado(registros, freno);
    }

    private CribarPersonas cribado(String registros, FrenoDeSalidas freno) {
        return new CribarPersonas(
                new Datos(dslServicio),
                transaccion,
                new CribadosRepositorio(),
                new PersonasPorCribarRepositorio(),
                freno,
                frenos,
                bitacora,
                control,
                new FuenteDeListasDoble(true, "F-" + UUID.randomUUID(), registros, ""),
                fuentes,
                fuentes,
                Reloj.delSistema(),
                "clave-sintetica-de-treinta-y-dos-o-mas",
                CriteriosSinteticos.CRIBADO,
                200,
                50);
    }

    private UUID persona(String nombre, String documento) {
        UUID id = usuario();
        fuentes.persona(id, nombre, documento, null);
        return id;
    }

    private static void aprobar(UUID usuario) {
        new ConsumidorDeVerificacionesKafka(
                        new Datos(dslServicio),
                        transaccion,
                        new PersonasPorCribarRepositorio(),
                        freno,
                        control,
                        Reloj.delSistema())
                .procesar(
                        UUID.randomUUID(),
                        java.time.Instant.now(),
                        "{\"decision\":\"APROBADA\",\"usuarioId\":\"%s\",\"verificacionId\":\"%s\"}"
                                .formatted(usuario, UUID.randomUUID()));
    }

    private UUID conCuentaAbierta(String nombre, String documento) {
        UUID id = persona(nombre, documento);
        aprobar(id);
        cribado("").pedidas();
        return id;
    }

    /** Lo que se le fue diciendo a nucleo-financiero, en orden: {@code habilitadas}. */
    private static List<Boolean> avisos(UUID persona) {
        return cuerpos(persona).stream()
                .map(c -> c.get("habilitadas").asBoolean())
                .toList();
    }

    private static List<JsonNode> cuerpos(UUID persona) {
        return dslFixtura
                .fetch(
                        """
                        SELECT payload::text FROM cumplimiento.evento_dominio
                         WHERE tipo = 'cumplimiento.salidas_actualizadas' AND agregado_id = ? ORDER BY ocurrido_en, id
                        """,
                        persona)
                .getValues(0, String.class)
                .stream()
                .map(FrenoDeSalidasRepositorioTest::json)
                .sorted(java.util.Comparator.comparing(
                        c -> OffsetDateTime.parse(c.get("decididaEn").asText())))
                .toList();
    }

    private static JsonNode json(String texto) {
        try {
            return new ObjectMapper().readTree(texto);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static UUID ultimoCribado(UUID persona) {
        return dslFixtura
                .fetchOne(
                        "SELECT id FROM cumplimiento.cribado_contraparte WHERE usuario_id = ? ORDER BY creado_en DESC LIMIT 1",
                        persona)
                .get(0, UUID.class);
    }

    private static void liberarCon(UUID cribado, UUID quien) {
        transaccion.execute(t -> liberarSalidas.ejecutar(cribado, "homonimo verificado", oficial(quien)));
    }

    private static int casos(UUID persona) {
        return dslFixtura
                .fetchOne("SELECT count(*)::int FROM cumplimiento.caso_investigacion_lft WHERE usuario_id = ?", persona)
                .get(0, Integer.class);
    }

    @Test
    @DisplayName("alta limpia: no saca dinero hasta que se la criba, y despues si, sin que intervenga nadie")
    void altaLimpia() {
        UUID persona = persona("Otra Persona Distinta", "7654321 LP");
        aprobar(persona);
        assertThat(avisos(persona)).containsExactly(false);
        cribado(LISTA).pedidas();
        assertThat(avisos(persona)).containsExactly(false, true);
    }

    @Test
    @DisplayName("alta con cualquier coincidencia: sigue sin sacar dinero, y no se abre ni un instante")
    void altaConCoincidencia() {
        UUID persona = persona("Persona Sintetica Listada", null);
        aprobar(persona);
        cribado(LISTA).pedidas();
        assertThat(avisos(persona)).containsExactly(false);
    }

    @Test
    @DisplayName("si el recorrido de la lista la alcanza antes que el aviso de su alta, el control de alta rige igual")
    void recorridoAntesQueElAlta() {
        UUID limpia = persona("Otra Persona Distinta", "7654321 LP");
        UUID soloElNombre = persona("Persona Sintetica Listada", "5555555 SC");
        cribado(LISTA).todas();
        assertThat(avisos(soloElNombre))
                .as("a revisar, con la cuenta sin abrir")
                .isEmpty();
        aprobar(limpia);
        aprobar(soloElNombre);
        cribado(LISTA).pedidas();
        assertThat(avisos(limpia)).containsExactly(false, true);
        assertThat(avisos(soloElNombre)).containsExactly(false);
    }

    @Test
    @DisplayName("cuenta abierta y lista nueva: una coincidencia fuerte frena; una a revisar, no")
    void cuentaAbierta() {
        UUID fuerte = conCuentaAbierta("Persona Sintetica Listada", "1234567 LP");
        UUID debil = conCuentaAbierta("Persona Sintetica Listada", "7654321 LP");
        UUID ajena = conCuentaAbierta("Otra Persona Distinta", "7654322 LP");
        cribado(LISTA).todas();
        assertThat(avisos(fuerte)).containsExactly(false, true, false);
        assertThat(avisos(debil)).containsExactly(false, true);
        assertThat(avisos(ajena)).containsExactly(false, true);
    }

    @Test
    @DisplayName("quien recarga su documento con la cuenta abierta no queda frenada mientras espera")
    void recaptura() {
        UUID persona = conCuentaAbierta("Otra Persona Distinta", "7654321 LP");
        aprobar(persona);
        assertThat(avisos(persona)).containsExactly(false, true);
    }

    @Test
    @DisplayName("dos personas: descartar no alcanza, quien descarto no libera y la segunda si, una sola vez")
    void dosPersonas() {
        UUID persona = conCuentaAbierta("Persona Sintetica Listada", "1234567 LP");
        cribado(LISTA).todas();
        UUID cribado = ultimoCribado(persona);
        UUID primera = usuario();
        UUID segunda = usuario();

        assertThatThrownBy(() -> liberarCon(cribado, segunda))
                .isInstanceOfSatisfying(
                        Conflicto.class, e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU143-19"));
        // Publicidad no sabe de personas: igual se resuelve. Y su pedido de datos no sale de Cumplimiento.
        var decidir = new CU143DecidirCoincidencia(
                consultar, (socio, quien) -> Respuesta.SIN_SABER, resolver, pedirDatos, liberar);
        assertThatThrownBy(() -> transaccion.execute(t -> decidir.pedirDatos(
                        cribado, List.of("DOMICILIO"), "Falta comparar el domicilio", oficial(primera))))
                .isInstanceOfSatisfying(
                        Conflicto.class, e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU143-11"));
        transaccion.execute(t -> decidir.resolver(
                cribado, "DESCARTADA", "homonimo sin relacion", "Consulta sintetica", oficial(primera)));
        assertThat(avisos(persona)).as("sigue frenada").containsExactly(false, true, false);
        assertThatThrownBy(() -> liberarCon(cribado, primera))
                .isInstanceOfSatisfying(
                        Conflicto.class, e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU143-20"));
        liberarCon(cribado, segunda);
        liberarCon(cribado, segunda);
        assertThat(avisos(persona)).containsExactly(false, true, false, true);
        assertThat(casos(persona)).isZero();
    }

    @Test
    @DisplayName("confirmada: queda frenada aunque fuera a revisar, se abre un caso y nadie la libera")
    void confirmada() {
        UUID persona = conCuentaAbierta("Persona Sintetica Listada", "7654321 LP");
        cribado(LISTA).todas();
        UUID cribado = ultimoCribado(persona);
        resolverCon(cribado, "CONFIRMADA", usuario());
        assertThat(avisos(persona)).containsExactly(false, true, false);
        assertThat(casos(persona)).isEqualTo(1);
        assertThatThrownBy(() -> liberarCon(cribado, usuario())).isInstanceOf(Conflicto.class);
        // La liberacion de un NEGOCIO (R-UIF-14) no sirve para una persona: seria saltarse las dos firmas.
        assertThatThrownBy(() -> transaccion.execute(
                        t -> liberar.ejecutar(cribado, "Resolucion sintetica", "Expediente 1", oficial(usuario()))))
                .isInstanceOfSatisfying(
                        Conflicto.class, e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU143-16"));
        assertThat(avisos(persona)).containsExactly(false, true, false);
    }

    @Test
    @DisplayName("con dos frenos, liberar uno no devuelve las salidas")
    void dosFrenos() {
        UUID persona = conCuentaAbierta("Persona Sintetica Listada", "1234567 LP");
        cribado(LISTA).todas();
        UUID uno = ultimoCribado(persona);
        cribado(LISTA).todas();
        UUID otro = ultimoCribado(persona);
        UUID primera = usuario();
        UUID segunda = usuario();
        resolverCon(uno, "DESCARTADA", primera);
        liberarCon(uno, segunda);
        assertThat(avisos(persona)).containsExactly(false, true, false);
        resolverCon(otro, "DESCARTADA", primera);
        liberarCon(otro, segunda);
        assertThat(avisos(persona)).containsExactly(false, true, false, true);
    }

    @Test
    @DisplayName("con el reloj de una replica atrasado, el aviso nuevo igual lleva una hora posterior al anterior")
    void relojAtrasado() {
        UUID persona = conCuentaAbierta("Persona Sintetica Listada", "1234567 LP");
        var atrasado = new FrenoDeSalidas(
                frenos, new bo.aportaya.plataforma.mensajeria.Outbox("cumplimiento"), () -> java.time.Instant.now()
                        .minusSeconds(3600));
        cribado(LISTA, atrasado).todas();
        assertThat(avisos(persona)).containsExactly(false, true, false);
    }

    @Test
    @DisplayName("pacto: el aviso lleva exactamente los campos acordados con nucleo-financiero, y ninguno dice por que")
    void pacto() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        JsonNode pacto = json(Files.readString(
                raiz.resolve("contratos/pactos/cumplimiento-nucleo-financiero-salidas-actualizadas.json")));
        UUID persona = persona("Otra Persona Distinta", "7654321 LP");
        aprobar(persona);
        JsonNode cuerpo = cuerpos(persona).getFirst();
        assertThat(cuerpo.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(() -> pacto.get("campos")
                .fieldNames());
        assertThat(cuerpo.get("usuarioId").asText()).isEqualTo(persona.toString());
    }
}
