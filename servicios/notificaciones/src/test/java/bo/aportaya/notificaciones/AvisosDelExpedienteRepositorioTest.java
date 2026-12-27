package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisoDeExpedienteAnulado;
import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente;
import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente.Resultado;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion;
import bo.aportaya.notificaciones.consumo.MovimientosDeEnsayo;
import bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta;
import bo.aportaya.notificaciones.dominio.VentanaDeEnvio;
import bo.aportaya.notificaciones.infraestructura.AvisosPreviosRepositorio;
import bo.aportaya.notificaciones.infraestructura.BandejaAlAlcanceRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import bo.aportaya.plataforma.datos.CalendarioDelCatalogo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Debido proceso: el aviso queda guardado, dice hasta cuando, y {@code garantia} recibe la constancia. */
class AvisosDelExpedienteRepositorioTest extends BaseDeMovimientos {

    private static final String DECLARADO = "garantia.incumplimiento_declarado";
    /** Miercoles 23 de diciembre de 2026, 15:00 en La Paz. El viernes 25 es feriado nacional en el catalogo. */
    private static final Instant MIERCOLES = Instant.parse("2026-12-23T19:00:00.123456789Z");

    private Instant hora = MIERCOLES;
    private AvisosDelExpediente avisos;

    @AfterEach
    void sinFeriadoDePrueba() {
        dslFixtura.execute("DELETE FROM catalogo.dia_no_habil WHERE descripcion = 'prueba del plazo del expediente'");
    }

    @BeforeEach
    void armarExpedientes() {
        // La base de pruebas no trae el calendario sembrado (sql/60_semillas/12-calendario-habil.sql).
        dslFixtura.execute(
                "INSERT INTO catalogo.dia_no_habil (fecha, descripcion, alcance) VALUES ('2026-12-25', 'prueba del plazo del expediente', 'NACIONAL') ON CONFLICT DO NOTHING");
        Datos datos = new Datos(dsl);
        var notificaciones = new NotificacionRepositorio();
        Reloj reloj = () -> hora;
        avisos = new AvisosDelExpediente(
                datos,
                notificaciones,
                new CU80DespacharNotificacion(
                        datos,
                        notificaciones,
                        new SupresionRepositorio(),
                        despachoDeAviso,
                        reloj,
                        new VentanaDeEnvio(LocalTime.of(8, 0), LocalTime.of(20, 0))),
                new BandejaAlAlcanceRepositorio(),
                new CalendarioDelCatalogo(dsl),
                new Outbox("notificaciones"),
                reloj,
                "notificaciones");
    }

    private Resultado novedad(String tema, UUID evento, String cuerpo) {
        var n = MovimientosDeEnsayo.leerExpediente(tema, evento, UUID.randomUUID(), MIERCOLES, cuerpo);
        return comoServicio(() -> avisos.avisar(n, sistema()));
    }

    private static String cuerpo(UUID expediente, UUID persona, String ademas) {
        return "{\"expedienteId\":\"%s\",\"codigoExpediente\":\"EXP-1\",\"usuarioId\":\"%s\"%s}"
                .formatted(expediente, persona, ademas);
    }

    private static String declarado(UUID expediente, UUID persona) {
        return cuerpo(
                expediente,
                persona,
                ",\"tipo\":\"APORTE_IMPAGO\",\"monto\":\"500.00\",\"moneda\":\"BOB\",\"diasHabilesDeDescargo\":\"5\"");
    }

    private int constancias(UUID expediente) {
        return contar(
                "SELECT count(*)::int FROM notificaciones.evento_dominio WHERE tipo = 'notificaciones.aviso_guardado' AND agregado_id = ?",
                expediente);
    }

    private JsonNode constancia(UUID expediente) throws Exception {
        assertThat(constancias(expediente)).isEqualTo(1);
        return new ObjectMapper()
                .readTree(dslFixtura
                        .fetchOne(
                                "SELECT payload::text FROM notificaciones.evento_dominio WHERE tipo = 'notificaciones.aviso_guardado' AND agregado_id = ?",
                                expediente)
                        .get(0, String.class));
    }

    @Test
    @DisplayName(
            "el expediente abierto dice motivo, monto, hasta cuando y como responder; la constancia lleva la misma fecha")
    void expedienteAbierto() throws Exception {
        UUID persona = fixtura.usuario();
        UUID expediente = UUID.randomUUID();
        UUID evento = UUID.randomUUID();
        String cuerpo = declarado(expediente, persona);

        assertThat(novedad(DECLARADO, evento, cuerpo)).isEqualTo(Resultado.AVISADO);
        assertThat(novedad(DECLARADO, evento, cuerpo)).isEqualTo(Resultado.YA_PROCESADO);

        var constancia = constancia(expediente);
        // Jueves 24, lunes 28, martes 29, miercoles 30 y jueves 31: el 25 es feriado y el fin de semana no cuenta.
        assertThat(constancia.path("fechaLimite").asText()).isEqualTo("2027-01-01T03:59:59Z");
        assertThat(constancia.path("guardadoEn").asText()).isEqualTo("2026-12-23T19:00:00.123456Z");
        assertThat(constancia.path("tipo").asText()).isEqualTo("DESCARGO_HABILITADO");
        var pacto = new ObjectMapper()
                .readTree(Files.readString(Path.of("")
                        .toAbsolutePath()
                        .resolve("../../contratos/pactos/notificaciones-garantia-aviso-guardado.json")
                        .normalize()));
        assertThat(constancia.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(() -> pacto.path("campos")
                .fieldNames());
        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .contains(
                        "una cuota de 500.00 BOB que no figura pagada",
                        "al menos hasta el 31/12/2026 23:59 (5 días hábiles)",
                        "Tus casos",
                        "EXP-1")
                .doesNotContain("APORTE_IMPAGO", "mora", "LEVE");
    }

    @Test
    @DisplayName(
            "garantia lo vuelve a publicar: la persona no recibe otro aviso y la constancia repite la fecha original")
    void publicadoDeNuevo() {
        UUID persona = fixtura.usuario();
        UUID expediente = UUID.randomUUID();
        String cuerpo = declarado(expediente, persona);
        assertThat(novedad(DECLARADO, UUID.randomUUID(), cuerpo)).isEqualTo(Resultado.AVISADO);

        hora = MIERCOLES.plus(Duration.ofDays(6));
        assertThat(novedad(DECLARADO, UUID.randomUUID(), cuerpo)).isEqualTo(Resultado.YA_AVISADO);

        assertThat(bandeja(persona)).hasSize(1);
        assertThat(constancias(expediente)).isEqualTo(2);
        assertThat(contar(
                        "SELECT count(DISTINCT payload)::int FROM notificaciones.evento_dominio WHERE tipo = 'notificaciones.aviso_guardado' AND agregado_id = ?",
                        expediente))
                .as("las dos constancias dicen lo mismo")
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "si la fecha que leyo ya paso, la persona recibe otro aviso con la fecha nueva y la constancia es la de ese aviso")
    void publicadoDeNuevoConLaFechaVencida() {
        UUID persona = fixtura.usuario();
        UUID expediente = UUID.randomUUID();
        String cuerpo = declarado(expediente, persona);
        assertThat(novedad(DECLARADO, UUID.randomUUID(), cuerpo)).isEqualTo(Resultado.AVISADO);

        // Miercoles 13 de enero: el primer plazo termino el 31 de diciembre.
        hora = MIERCOLES.plus(Duration.ofDays(21));
        UUID pedido = UUID.randomUUID();
        assertThat(novedad(DECLARADO, pedido, cuerpo)).isEqualTo(Resultado.AVISADO);
        assertThat(novedad(DECLARADO, pedido, cuerpo)).isEqualTo(Resultado.YA_PROCESADO);
        // Y otra vez al dia siguiente: el segundo aviso sigue vigente, no hay un tercero.
        hora = hora.plus(Duration.ofDays(1));
        assertThat(novedad(DECLARADO, UUID.randomUUID(), cuerpo)).isEqualTo(Resultado.YA_AVISADO);

        assertThat(bandeja(persona)).hasSize(2).anySatisfy(a -> assertThat(a.toString())
                .contains("20/01/2027 23:59"));
        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.evento_dominio WHERE tipo = 'notificaciones.aviso_guardado' AND agregado_id = ? AND payload->>'guardadoEn' = '2027-01-13T19:00:00.123456Z' AND payload->>'fechaLimite' = '2027-01-21T03:59:59Z'",
                        expediente))
                .as("la constancia del aviso nuevo, y su repeticion")
                .isEqualTo(2);
    }

    @Test
    @DisplayName("con todo suprimido y sin telefono ni correo, el aviso queda en la app y la constancia sale igual")
    void todoSuprimido() {
        UUID persona = fixtura.usuario();
        UUID expediente = UUID.randomUUID();
        for (String canal : new String[] {"IN_APP", "PUSH", "CORREO"}) {
            dslFixtura.execute(
                    """
                    INSERT INTO notificaciones.lista_supresion
                        (id, identificador, canal, motivo, categoria, activa, agregado_en, permanente)
                    VALUES (gen_random_uuid(), ?, ?, 'SOLICITUD_LEGAL', 'TODAS', true, now(), true)
                    """,
                    persona.toString(),
                    canal);
        }

        assertThat(novedad(DECLARADO, UUID.randomUUID(), declarado(expediente, persona)))
                .isEqualTo(Resultado.AVISADO);

        assertThat(bandeja(persona)).hasSize(1);
        assertThat(constancias(expediente)).isEqualTo(1);
    }

    @ParameterizedTest(name = "{0} {1} -> {2}")
    @CsvSource(
            delimiter = '|',
            value = {
                "descargo_por_vencer | ,\"fechaLimite\":\"2026-12-24T19:00:00Z\" | Te queda poco para responder | DESCARGO_POR_VENCER | 24/12/2026 15:00",
                "descargo_resuelto | ,\"aceptado\":\"true\",\"diasHabilesDeApelacion\":\"5\" | Aceptamos lo que nos contaste | DESCARGO_RESUELTO | queda cerrado",
                "descargo_resuelto | ,\"aceptado\":\"false\",\"diasHabilesDeApelacion\":\"5\" | Respondimos tu descargo | DESCARGO_RESUELTO | 31/12/2026 23:59",
                "expediente_firme | '' | Terminó el plazo de tu expediente | EXPEDIENTE_FIRME | quedó firme",
                "apelacion_resuelta | ,\"aceptada\":\"true\" | Aceptamos tu apelación | APELACION_RESUELTA | te dio la razón",
                "apelacion_resuelta | ,\"aceptada\":\"false\" | Respondimos tu apelación | APELACION_RESUELTA | no cambió la decisión"
            })
    @DisplayName("cada paso del expediente deja su aviso y su constancia, y sale al telefono")
    void cadaPaso(String tema, String ademas, String titulo, String tipo, String dice) throws Exception {
        proveedorDePush();
        UUID persona = personaConTelefono();
        UUID expediente = UUID.randomUUID();

        assertThat(novedad("garantia." + tema, UUID.randomUUID(), cuerpo(expediente, persona, ademas)))
                .isEqualTo(Resultado.AVISADO);

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith(titulo + " |")
                .contains(dice);
        assertThat(constancia(expediente).path("tipo").asText()).isEqualTo(tipo);
        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.notificacion WHERE usuario_id = ? AND clave_deduplicacion LIKE '%:PUSH' AND estado = 'EN_COLA'",
                        persona))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("limite: un recordatorio que llega con el plazo vencido no avisa ni deja constancia")
    void recordatorioTarde() {
        UUID persona = fixtura.usuario();
        UUID expediente = UUID.randomUUID();

        assertThat(novedad(
                        "garantia.descargo_por_vencer",
                        UUID.randomUUID(),
                        cuerpo(expediente, persona, ",\"fechaLimite\":\"2026-12-23T18:00:00Z\"")))
                .isEqualTo(Resultado.PLAZO_VENCIDO);

        assertThat(bandeja(persona)).isEmpty();
        assertThat(constancias(expediente)).isZero();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"descargo_por_vencer", "expediente_firme"})
    @DisplayName(
            "sale una vez por cada plazo: con la misma fecha no se repite, y si el plazo empezo de nuevo avisa otra vez")
    void unaVezPorPlazo(String tema) {
        UUID persona = fixtura.usuario();
        UUID expediente = UUID.randomUUID();
        String primero = cuerpo(expediente, persona, ",\"fechaLimite\":\"2026-12-24T19:00:00Z\"");
        String segundo = cuerpo(expediente, persona, ",\"fechaLimite\":\"2027-01-11T19:00:00Z\"");

        assertThat(novedad("garantia." + tema, UUID.randomUUID(), primero)).isEqualTo(Resultado.AVISADO);
        assertThat(novedad("garantia." + tema, UUID.randomUUID(), primero)).isEqualTo(Resultado.YA_AVISADO);
        assertThat(novedad("garantia." + tema, UUID.randomUUID(), segundo)).isEqualTo(Resultado.AVISADO);
        assertThat(novedad("garantia." + tema, UUID.randomUUID(), segundo)).isEqualTo(Resultado.YA_AVISADO);

        assertThat(bandeja(persona)).hasSize(2);
    }

    @Test
    @DisplayName("limite: un «quedó firme» sin fecha, de antes de este cambio, avisa una sola vez")
    void firmeSinFecha() {
        UUID persona = fixtura.usuario();
        String cuerpo = cuerpo(UUID.randomUUID(), persona, "");

        assertThat(novedad("garantia.expediente_firme", UUID.randomUUID(), cuerpo))
                .isEqualTo(Resultado.AVISADO);
        assertThat(novedad("garantia.expediente_firme", UUID.randomUUID(), cuerpo))
                .isEqualTo(Resultado.YA_AVISADO);
        assertThat(bandeja(persona)).hasSize(1);
    }

    private AvisoDeExpedienteAnulado anulaciones() {
        var notificaciones = new NotificacionRepositorio();
        Datos datos = new Datos(dsl);
        Reloj reloj = () -> hora;
        return new AvisoDeExpedienteAnulado(
                datos,
                notificaciones,
                new CU80DespacharNotificacion(
                        datos,
                        notificaciones,
                        new SupresionRepositorio(),
                        despachoDeAviso,
                        reloj,
                        new VentanaDeEnvio(LocalTime.of(8, 0), LocalTime.of(20, 0))),
                new AvisosPreviosRepositorio(),
                new BandejaAlAlcanceRepositorio(),
                "notificaciones");
    }

    private static String desestimado(UUID expediente, UUID persona, String origen) throws Exception {
        var mapeador = new ObjectMapper();
        var cuerpo = (ObjectNode) mapeador.readTree(Files.readString(Path.of("")
                        .toAbsolutePath()
                        .resolve("../../contratos/pactos/garantia-notificaciones-atraso-desestimado.json")
                        .normalize()))
                .path("ejemplo");
        cuerpo.put("expedienteId", expediente.toString());
        cuerpo.put("usuarioId", persona.toString());
        cuerpo.put("origen", origen);
        return cuerpo.toString();
    }

    private AvisoDeExpedienteAnulado.Resultado anulado(UUID evento, UUID expediente, UUID persona) throws Exception {
        var anulacion = MovimientosDeEnsayo.leerAnulacion(
                        evento, MIERCOLES, desestimado(expediente, persona, "ANULACION"))
                .orElseThrow();
        return comoServicio(() -> anulaciones().avisar(anulacion, sistema()));
    }

    @Test
    @DisplayName("anulado: a quien se le aviso la apertura se le dice una sola vez, aunque el evento se repita")
    void anuladoSeAvisaUnaVez() throws Exception {
        UUID persona = fixtura.usuario();
        UUID expediente = UUID.randomUUID();
        novedad(DECLARADO, UUID.randomUUID(), declarado(expediente, persona));
        UUID evento = UUID.randomUUID();

        assertThat(anulado(evento, expediente, persona)).isEqualTo(AvisoDeExpedienteAnulado.Resultado.AVISADO);
        assertThat(anulado(evento, expediente, persona)).isEqualTo(AvisoDeExpedienteAnulado.Resultado.YA_PROCESADO);
        assertThat(anulado(UUID.randomUUID(), expediente, persona))
                .isEqualTo(AvisoDeExpedienteAnulado.Resultado.YA_AVISADO);

        assertThat(bandeja(persona)).hasSize(2);
        // La cuota de 500.00 sigue sin pagar: el aviso dice que anular no la cancela, sin afirmar que se deba o no.
        assertThat(bandeja(persona))
                .filteredOn(a -> a.toString().startsWith("Anulamos el caso por mora |"))
                .singleElement()
                .asString()
                .contains(
                        "Anulamos el caso por mora EXP-1.",
                        "Anular el caso no cancela la cuota: si la tenés pendiente, sigue pendiente.",
                        "Tus casos")
                .doesNotContainIgnoringCase("debés")
                .doesNotContainIgnoringCase("deuda")
                .doesNotContain("500");
        assertThat(constancias(expediente)).as("anular no abre ningun plazo").isEqualTo(1);
    }

    @Test
    @DisplayName("anulado sin aviso de apertura a esa persona: no se le nombra un caso que no conoce")
    void anuladoSinAvisoDeApertura() throws Exception {
        UUID persona = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID expediente = UUID.randomUUID();
        novedad(DECLARADO, UUID.randomUUID(), declarado(expediente, otra));

        assertThat(anulado(UUID.randomUUID(), expediente, persona))
                .isEqualTo(AvisoDeExpedienteAnulado.Resultado.SIN_AVISO_DE_APERTURA);
        assertThat(anulado(UUID.randomUUID(), UUID.randomUUID(), persona))
                .isEqualTo(AvisoDeExpedienteAnulado.Resultado.SIN_AVISO_DE_APERTURA);

        assertThat(bandeja(persona)).isEmpty();
    }

    @Test
    @DisplayName(
            "anulado con la apertura guardada en una bandeja que no puede abrir y sin salir por fuera: no hubo aviso")
    void anuladoSinQueLaAperturaLeLlegara() throws Exception {
        UUID persona = fixtura.usuario();
        UUID expediente = UUID.randomUUID();
        new BandejaAlAlcanceRepositorio()
                .anotar(dslFixtura, persona, AccesoDeLaCuenta.RESTRINGIDO, MIERCOLES.atOffset(ZoneOffset.UTC));
        assertThat(novedad(DECLARADO, UUID.randomUUID(), declarado(expediente, persona)))
                .isEqualTo(Resultado.AVISADO_SIN_CONSTANCIA);

        assertThat(anulado(UUID.randomUUID(), expediente, persona))
                .isEqualTo(AvisoDeExpedienteAnulado.Resultado.SIN_AVISO_DE_APERTURA);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"DESCARGO", "APELACION"})
    @DisplayName("un descargo o una apelacion aceptados ya tienen su aviso: este no suma otro")
    void desestimadoPorOtraVia(String origen) throws Exception {
        assertThat(MovimientosDeEnsayo.leerAnulacion(
                        UUID.randomUUID(), MIERCOLES, desestimado(UUID.randomUUID(), UUID.randomUUID(), origen)))
                .isEmpty();
    }

    @Test
    @DisplayName("invalido: un origen desconocido se rechaza y queda en la cola de fallos")
    void origenDesconocido() throws Exception {
        String cuerpo = desestimado(UUID.randomUUID(), UUID.randomUUID(), "OTRO");

        assertThatThrownBy(() -> MovimientosDeEnsayo.leerAnulacion(UUID.randomUUID(), MIERCOLES, cuerpo))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
