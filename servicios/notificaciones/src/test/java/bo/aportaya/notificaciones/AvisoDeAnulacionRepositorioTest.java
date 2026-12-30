package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisoDeExpedienteAnulado;
import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente.Resultado;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion;
import bo.aportaya.notificaciones.consumo.MovimientosDeEnsayo;
import bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta;
import bo.aportaya.notificaciones.dominio.VentanaDeEnvio;
import bo.aportaya.notificaciones.infraestructura.AvisosPreviosRepositorio;
import bo.aportaya.notificaciones.infraestructura.BandejaAlAlcanceRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** El aviso de un caso anulado: una sola vez y solo a quien supo de la apertura. */
class AvisoDeAnulacionRepositorioTest extends BaseDeAvisosDelExpediente {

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

    @Test
    @DisplayName("limite: el aviso previo de un cobro sale una vez, con el plazo del descargo y su constancia")
    void elAvisoPrevioDelCobro() throws Exception {
        UUID persona = fixtura.usuario();
        UUID reverso = UUID.randomUUID();
        UUID evento = UUID.randomUUID();
        String cuerpo =
                "{\"referenciaId\":\"%s\",\"usuarioId\":\"%s\",\"monto\":\"30.00\",\"moneda\":\"BOB\",\"diasHabilesDeDescargo\":\"5\",\"delNegocio\":\"false\"}"
                        .formatted(reverso, persona);
        String tema = "nucleo_financiero.restitucion_por_avisar";
        dslFixtura.execute(Files.readString(Path.of("")
                .toAbsolutePath()
                .resolve("../../sql/60_semillas/15-eventos-y-plantillas.sql")
                .normalize()));

        assertThat(novedad(tema, evento, cuerpo)).isEqualTo(Resultado.AVISADO);
        assertThat(novedad(tema, evento, cuerpo)).isEqualTo(Resultado.YA_PROCESADO);

        var carga = constancia(reverso);
        assertThat(carga.path("tipo").asText()).isEqualTo("RESTITUCION_HABILITADA");
        assertThat(Instant.parse(carga.path("fechaLimite").asText())).isAfter(MIERCOLES.plus(5, ChronoUnit.DAYS));
    }

    @Test
    @DisplayName("limite: a quien representa un negocio se le dice que el cobro es del negocio, no suyo")
    void elAvisoAQuienRepresenta() throws Exception {
        UUID persona = fixtura.usuario();
        UUID reverso = UUID.randomUUID();
        String cuerpo =
                "{\"referenciaId\":\"%s\",\"usuarioId\":\"%s\",\"monto\":\"30.00\",\"moneda\":\"BOB\",\"diasHabilesDeDescargo\":\"5\",\"delNegocio\":\"true\"}"
                        .formatted(reverso, persona);
        dslFixtura.execute(Files.readString(Path.of("")
                .toAbsolutePath()
                .resolve("../../sql/60_semillas/15-eventos-y-plantillas.sql")
                .normalize()));

        assertThat(novedad("nucleo_financiero.restitucion_por_avisar", UUID.randomUUID(), cuerpo))
                .isEqualTo(Resultado.AVISADO);

        assertThat(constancia(reverso).path("tipo").asText()).isEqualTo("RESTITUCION_DE_NEGOCIO_HABILITADA");
        assertThat(dslFixtura
                        .fetch(
                                "SELECT titulo || ' | ' || resumen FROM notificaciones.bandeja_entrada WHERE usuario_id = ?",
                                persona)
                        .getValues(0, String.class))
                .singleElement()
                .asString()
                .startsWith("Hay un cobro para tu negocio |")
                .contains("cobrarle a tu negocio");
    }
}
