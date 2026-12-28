package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU134AvisarMedida;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Hechos;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Relacion;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Instant;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-134 contra PostgreSQL real: hasta que hora de La Paz puede defenderse la persona. */
class CU134PlazoEnLaPazTest extends EscenarioDeCU134 {

    /** Mañana a las 21:00 de La Paz: en UTC ya es el dia siguiente. */
    private static final ZonedDateTime DE_NOCHE =
            ZonedDateTime.now(Reloj.ZONA).plusDays(1).with(LocalTime.of(21, 0));

    private Instant ahora;
    private CU134GestionarMedida conReloj;
    private CU134AvisarMedida avisosConReloj;

    @BeforeEach
    void reloj() {
        ahora = DE_NOCHE.toInstant();
        conReloj = new CU134GestionarMedida(
                new Datos(dsl),
                new MedidasDeCuentaRepositorio(),
                new AccesosRepositorio(),
                (actor, evidencia, acto, recurso) -> EVIDENCIA.equals(evidencia),
                new Outbox("identidad"),
                () -> ahora);
        avisosConReloj = new CU134AvisarMedida(
                new Datos(dsl),
                new MedidasDeCuentaRepositorio(),
                new AccesosRepositorio(),
                (actor, evidencia, acto, recurso) -> false,
                new Outbox("identidad"),
                () -> ahora,
                false);
    }

    @Test
    @DisplayName(
            "rechaza la apelacion a las 00:00 de La Paz del dia siguiente, y la acepta a las 22:00 y a las 23:59:59"
                    + " del ultimo dia")
    void apelarHastaElFinalDelDia() {
        for (var hora : List.of(LocalTime.of(22, 0), LocalTime.of(23, 59, 59))) {
            UUID participante = persona();
            UUID id = decididaDeNoche(participante);
            ahora = ultimoDia(id).with(hora).toInstant();
            assertThat(apelar(id, participante).expediente().estado()).isEqualTo("EN_APELACION");
        }

        UUID participante = persona();
        UUID id = decididaDeNoche(participante);
        ahora = ultimoDia(id).plusDays(1).with(LocalTime.MIDNIGHT).toInstant();
        assertThatThrownBy(() -> apelar(id, participante)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU134-10"));
    }

    @Test
    @DisplayName(
            "rechaza decidir sin descargo hasta el final del dia de La Paz, y el acuse escrito en otra zona horaria"
                    + " da el mismo limite")
    void descargoHastaElFinalDelDia() {
        UUID analista = persona();
        UUID enLaPaz = propuesta(analista, persona());
        UUID enUtc = propuesta(analista, persona());
        OffsetDateTime entrega = DE_NOCHE.toOffsetDateTime();
        var uno = avisada(enLaPaz, analista, entrega);
        var otro = avisada(enUtc, analista, entrega.withOffsetSameInstant(ZoneOffset.UTC));

        var limite = uno.expediente().fechaLimiteDescargo();
        assertThat(limite.atZoneSameInstant(Reloj.ZONA).toLocalTime()).isEqualTo(LocalTime.of(23, 59, 59));
        assertThat(otro.expediente().fechaLimiteDescargo()).isAtSameInstantAs(limite);

        ahora = limite.toInstant().minusSeconds(3600);
        assertThatThrownBy(() -> decidirCon(enUtc)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU134-07"));
        ahora = limite.toInstant().plusSeconds(1);
        assertThat(decidirCon(enUtc).expediente().estado()).isEqualTo("DECIDIDA");
    }

    private UUID decididaDeNoche(UUID participante) {
        ahora = DE_NOCHE.toInstant();
        UUID analista = persona();
        UUID id = propuesta(analista, participante);
        avisada(id, analista, DE_NOCHE.toOffsetDateTime());
        transaccion.execute(e -> conReloj.descargo(
                id, "Presento mi descargo con los comprobantes de mis pagos.", List.of(), como(participante)));
        decidirCon(id);
        return id;
    }

    private CU134GestionarMedida.Vista avisada(UUID id, UUID analista, OffsetDateTime cuando) {
        explicar(id, analista, new Hechos(Relacion.NINGUNA, HECHOS));
        return transaccion.execute(e -> avisosConReloj.registrar(id, visto(cuando), notificaciones()));
    }

    private static UUID propuesta(UUID analista, UUID participante) {
        return proponer(analista, participante, "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", false)
                .expediente()
                .id();
    }

    private CU134GestionarMedida.Vista decidirCon(UUID id) {
        return transaccion.execute(e -> conReloj.decidir(
                id,
                "CONFIRMADA",
                "La evidencia del sistema y el descargo se ponderaron y sostienen la medida propuesta.",
                Optional.of(RAZONES),
                EVIDENCIA,
                como(persona())));
    }

    private CU134GestionarMedida.Vista apelar(UUID id, UUID participante) {
        return transaccion.execute(e -> conReloj.apelar(
                id, "No fui yo: adjunto la denuncia policial del robo del telefono.", como(participante)));
    }

    /** El dia de La Paz que la base guardo como ultimo para apelar. */
    private static ZonedDateTime ultimoDia(UUID id) {
        return siembra.fetchSingle(
                        "SELECT fecha_limite_apelacion FROM identidad.expediente_medida_cuenta WHERE id = ?", id)
                .get(0, OffsetDateTime.class)
                .atZoneSameInstant(Reloj.ZONA);
    }
}
