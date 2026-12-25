package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.AvisarEntregaEnEspera;
import bo.aportaya.entregas.aplicacion.AvisarEntregaEnEspera.PeriodoSinCompletar;
import bo.aportaya.entregas.aplicacion.AvisarEntregaEnEspera.Resultado;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.TurnoDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 62: {@code entregas} le pone nombre a quien esperaba cobrar el periodo que no se completo. */
class EntregaEnEsperaRepositorioTest extends BaseDeSagaAutomatica {

    private static final String EN_ESPERA = "entregas.entrega_en_espera";

    private AvisarEntregaEnEspera avisar;

    @BeforeEach
    void armarElAviso() {
        avisar = new AvisarEntregaEnEspera(
                new Datos(dsl),
                new TurnoDelGrupoRepositorio(),
                new DesembolsoRepositorio(),
                new Outbox("entregas"),
                Reloj.delSistema());
    }

    private Resultado llega(PeriodoSinCompletar evento) {
        return transaccion.execute(t -> avisar.procesar(evento));
    }

    private static PeriodoSinCompletar evento(Caso c) {
        return new PeriodoSinCompletar(UUID.randomUUID(), UUID.randomUUID(), c.e().periodoId(), c.e().grupoId());
    }

    private JsonNode carga(String tipo, UUID agregado, String pacto) throws Exception {
        var json = new ObjectMapper();
        var carga = json.readTree(texto(
                "SELECT payload::text FROM entregas.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                tipo,
                agregado));
        var campos = json.readTree(Files.readString(Path.of("")
                        .toAbsolutePath()
                        .resolve("../../contratos/pactos/entregas-notificaciones-" + pacto + ".json")
                        .normalize()))
                .path("campos");
        assertThat(carga.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(campos::fieldNames);
        return carga;
    }

    @Test
    @DisplayName("avisa a la persona del turno, una vez, con los campos del pacto")
    void aLaPersonaDelTurno() throws Exception {
        var c = conTurno();
        var evento = evento(c);

        assertThat(llega(evento)).isEqualTo(Resultado.AVISADA);
        assertThat(llega(evento)).isEqualTo(Resultado.DUPLICADO);

        assertThat(eventos(EN_ESPERA, c.e().periodoId())).isEqualTo(1);
        assertThat(carga(EN_ESPERA, c.e().periodoId(), "entrega-en-espera")
                        .path("usuarioId")
                        .asText())
                .isEqualTo(c.usuario().toString());
    }

    @Test
    @DisplayName("si el pago ya se pidio, no dice «en espera»; y el pedido dice de quien es y de que periodo")
    void yaOrdenada() throws Exception {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        cuentaDelBeneficiario(c, true);
        automatica.recibir(aviso(c, "COMPLETO"));

        assertThat(llega(evento(c))).isEqualTo(Resultado.YA_ORDENADA);

        assertThat(eventos(EN_ESPERA, c.e().periodoId())).isZero();
        var ordenado = carga("entregas.desembolso_ordenado", ordenDe(c), "desembolso-ordenado");
        assertThat(ordenado.path("usuarioId").asText()).isEqualTo(c.usuario().toString());
        assertThat(ordenado.path("periodoId").asText())
                .isEqualTo(c.e().periodoId().toString());
    }

    @Test
    @DisplayName("sin el turno falla y no queda marcado: cuando llega, el mismo evento avisa")
    void sinTurnoTodavia() {
        var c = casoSinReplica();
        var evento = evento(c);
        assertThatThrownBy(() -> llega(evento)).isInstanceOf(IllegalStateException.class);

        turnosCU.procesar(turnos(c, 1));

        assertThat(llega(evento)).isEqualTo(Resultado.AVISADA);
    }

    @Test
    @DisplayName("rechaza: el turno del periodo es de otro grupo")
    void otroGrupo() {
        var c = conTurno();
        var ajeno = new PeriodoSinCompletar(UUID.randomUUID(), UUID.randomUUID(), c.e().periodoId(), UUID.randomUUID());

        assertThatThrownBy(() -> llega(ajeno)).isInstanceOf(IllegalArgumentException.class);
        assertThat(eventos(EN_ESPERA, c.e().periodoId())).isZero();
    }
}
