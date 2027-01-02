package bo.aportaya.notificaciones.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.dominio.puertos.AportesParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

/**
 * H12.S1.M2 · {@link GruposParaAvisosPorHttp} y {@link AportesParaAvisosPorHttp} contra el DOBLE que sirve el ejemplo del
 * pacto PROPUESTO (los endpoints no existen todavía en grupos ni en aportes). Tres niveles (regla 65): correcto (el
 * ejemplo), límite (antes del sorteo, lista vacía, paginación) e inválido (lo que viola el pacto).
 */
class GruposYAportesParaAvisosPorHttpTest {

    private static final String GRUPOS = "grupos-notificaciones-destinatarios-consulta.json";
    private static final String APORTES = "aportes-notificaciones-obligaciones-consulta.json";
    private static final UUID GRUPO = UUID.fromString("e0000000-0000-4000-8000-000000000001");
    private static final UUID CORRELACION = UUID.randomUUID();
    private static final LocalDate DESDE = LocalDate.parse("2026-12-01");
    private static final LocalDate HASTA = LocalDate.parse("2026-12-31");

    private DuenoDeEnsayo dueno;
    private GruposParaAvisos grupos;
    private AportesParaAvisos aportes;

    @BeforeEach
    void levantar() throws Exception {
        dueno = new DuenoDeEnsayo();
        grupos = new GruposParaAvisosPorHttp(Pactos.cliente(dueno, "grupos"));
        aportes = new AportesParaAvisosPorHttp(Pactos.cliente(dueno, "aportes"));
    }

    @AfterEach
    void bajar() {
        dueno.close();
    }

    @Test
    @DisplayName(
            "correcto: Dado el ejemplo del pacto de grupos · Cuando se consulta el grupo · Entonces vuelven nombre, cupos, fecha de sorteo y cada titular con su usuario y su turno")
    void grupoCorrecto() {
        dueno.responde(200, Pactos.texto(Pactos.ejemplo(GRUPOS, "grupo-con-turnos")));

        var grupo = grupos.grupo(GRUPO, CORRELACION).orElseThrow();

        assertThat(grupo.nombre()).isEqualTo("Pasanaku sintetico");
        assertThat(grupo.cuposTotales()).isEqualTo(2);
        assertThat(grupo.fechaSorteo()).isEqualTo(LocalDate.parse("2026-12-10"));
        var segundo = grupo.delParticipante(UUID.fromString("e0000000-0000-4000-8000-000000000022"))
                .orElseThrow();
        assertThat(segundo.usuarioId()).isEqualTo(UUID.fromString("e0000000-0000-4000-8000-000000000032"));
        assertThat(segundo.turno()).isEqualTo(1);
        assertThat(segundo.fechaTurno()).isEqualTo(LocalDate.parse("2026-12-04"));
        assertThat(dueno.recibidos.get(0).rutaYConsulta()).isEqualTo("/grupos/" + GRUPO + "/destinatarios-de-avisos");
    }

    @Test
    @DisplayName(
            "limite: antes del sorteo (sin fecha de sorteo, sin turnos) se lee igual; 404 es vacio; un campo de mas se tolera")
    void grupoLimite() {
        ObjectNode antes = Pactos.ejemplo(GRUPOS, "grupo-con-turnos");
        antes.putNull("fechaSorteo");
        antes.withArray("integrantes")
                .forEach(i -> ((ObjectNode) i).putNull("turno").putNull("fechaTurno"));
        antes.put("campoNuevoDelProductor", "x");
        dueno.responde(200, Pactos.texto(antes));

        var grupo = grupos.grupo(GRUPO, CORRELACION).orElseThrow();
        assertThat(grupo.fechaSorteo()).isNull();
        assertThat(grupo.integrantes()).allSatisfy(i -> assertThat(i.turno()).isNull());

        dueno.responde(404, "");
        assertThat(grupos.grupo(GRUPO, CORRELACION)).isEmpty();
    }

    @Test
    @DisplayName(
            "rechaza grupos fuera del pacto: otro grupo, sin usuario, turno fuera de rango, turno sin fecha, participante repetido, sin nombre")
    void grupoInvalido() {
        ObjectNode otro = Pactos.ejemplo(GRUPOS, "grupo-con-turnos")
                .put("grupoId", UUID.randomUUID().toString());
        ObjectNode sinUsuario = Pactos.ejemplo(GRUPOS, "grupo-con-turnos");
        ((ObjectNode) sinUsuario.withArray("integrantes").get(0)).putNull("usuarioId");
        ObjectNode turnoFuera = Pactos.ejemplo(GRUPOS, "grupo-con-turnos");
        ((ObjectNode) turnoFuera.withArray("integrantes").get(0)).put("turno", 3);
        ObjectNode turnoSinFecha = Pactos.ejemplo(GRUPOS, "grupo-con-turnos");
        ((ObjectNode) turnoSinFecha.withArray("integrantes").get(0)).putNull("fechaTurno");
        ObjectNode repetido = Pactos.ejemplo(GRUPOS, "grupo-con-turnos");
        ((ObjectNode) repetido.withArray("integrantes").get(1))
                .put("participanteId", "e0000000-0000-4000-8000-000000000021");
        ObjectNode sinNombre = Pactos.ejemplo(GRUPOS, "grupo-con-turnos").put("nombre", " ");

        for (ObjectNode malo : new ObjectNode[] {otro, sinUsuario, turnoFuera, turnoSinFecha, repetido, sinNombre}) {
            dueno.responde(200, Pactos.texto(malo));
            assertThatThrownBy(() -> grupos.grupo(GRUPO, CORRELACION))
                    .as(malo.toString())
                    .isInstanceOf(RespuestaFueraDeContrato.class);
        }
    }

    @Test
    @DisplayName(
            "correcto: Dado el ejemplo del pacto de aportes · Cuando se piden las abiertas de diciembre · Entonces vuelve la obligacion con su saldo y su moneda, y la consulta lleva el rango y el limite")
    void aportesCorrecto() {
        dueno.responde(200, Pactos.texto(Pactos.ejemplo(APORTES, "abiertas")));

        var pagina = aportes.abiertas(DESDE, HASTA, null, 60, CORRELACION);

        assertThat(pagina.siguiente()).isNull();
        assertThat(pagina.obligaciones()).singleElement().satisfies(o -> {
            assertThat(o.saldoPendiente()).isEqualByComparingTo(new BigDecimal("500.00"));
            assertThat(o.moneda()).isEqualTo("BOB");
            assertThat(o.fechaLimitePago()).isEqualTo(LocalDate.parse("2026-12-05"));
        });
        assertThat(dueno.recibidos.get(0).rutaYConsulta())
                .isEqualTo(
                        "/aportes/obligaciones/abiertas-por-vencimiento?desde=2026-12-01&hasta=2026-12-31&limite=60");
    }

    @Test
    @DisplayName(
            "limite: lista vacia; vencimiento en el borde del rango; cursor de la pagina siguiente viaja en la consulta")
    void aportesLimite() {
        dueno.responde(200, "{\"obligaciones\":[],\"proximoDespuesDe\":null,\"proximoDespuesDeId\":null}");
        assertThat(aportes.abiertas(DESDE, HASTA, null, 60, CORRELACION).obligaciones())
                .isEmpty();

        ObjectNode borde = Pactos.ejemplo(APORTES, "abiertas");
        ((ObjectNode) borde.withArray("obligaciones").get(0)).put("fechaLimitePago", "2026-12-31");
        UUID cursorId = UUID.randomUUID();
        borde.put("proximoDespuesDe", "2026-12-31").put("proximoDespuesDeId", cursorId.toString());
        dueno.responde(200, Pactos.texto(borde));
        var pagina = aportes.abiertas(DESDE, HASTA, null, 1, CORRELACION);
        assertThat(pagina.siguiente()).isEqualTo(new AportesParaAvisos.Cursor(LocalDate.parse("2026-12-31"), cursorId));

        dueno.responde(200, "{\"obligaciones\":[]}");
        aportes.abiertas(DESDE, HASTA, pagina.siguiente(), 1, CORRELACION);
        assertThat(dueno.recibidos.get(dueno.recibidos.size() - 1).rutaYConsulta())
                .endsWith("&despuesDe=2026-12-31&despuesDeId=" + cursorId);
    }

    @Test
    @DisplayName(
            "rechaza aportes fuera del pacto: saldo negativo, tres decimales, moneda que no se opera, fuera del rango (esas cuotas se cuentan y se apartan), cursor a medias, mas que el limite, 404")
    void aportesInvalido() {
        String[][] cambios = {
            {"saldoPendiente", "{\"monto\":\"-1.00\",\"moneda\":\"BOB\"}"},
            {"saldoPendiente", "{\"monto\":\"1.005\",\"moneda\":\"BOB\"}"},
            {"saldoPendiente", "{\"monto\":\"1.00\",\"moneda\":\"EUR\"}"},
            {"fechaLimitePago", "\"2027-01-01\""},
        };
        var registro = new ListAppender<ILoggingEvent>();
        registro.start();
        ((Logger) LoggerFactory.getLogger(AportesParaAvisosPorHttp.class)).addAppender(registro);
        for (String[] cambio : cambios) {
            String cuerpo = Pactos.texto(Pactos.ejemplo(APORTES, "abiertas"))
                    .replaceFirst("\"" + cambio[0] + "\":(\\{[^}]*}|\"[^\"]*\")", "\"" + cambio[0] + "\":" + cambio[1]);
            dueno.responde(200, cuerpo);
            var pagina = aportes.abiertas(DESDE, HASTA, null, 60, CORRELACION);
            assertThat(pagina.obligaciones()).as(cuerpo).isEmpty();
            assertThat(pagina.ilegibles()).as(cuerpo).isEqualTo(1);
        }
        assertThat(registro.list)
                .hasSize(cambios.length)
                .allSatisfy(linea -> assertThat(linea.getFormattedMessage())
                        .contains(Pactos.ejemplo(APORTES, "abiertas").findValue("obligacionId").asText())
                        .doesNotContain("-1.00", "1.005", "EUR"));
        ObjectNode aMedias = Pactos.ejemplo(APORTES, "abiertas").put("proximoDespuesDe", "2026-12-05");
        dueno.responde(200, Pactos.texto(aMedias));
        assertThatThrownBy(() -> aportes.abiertas(DESDE, HASTA, null, 60, CORRELACION))
                .isInstanceOf(RespuestaFueraDeContrato.class);
        dueno.responde(200, Pactos.texto(Pactos.ejemplo(APORTES, "abiertas")));
        assertThatThrownBy(() -> aportes.abiertas(DESDE, HASTA, null, 0, CORRELACION))
                .isInstanceOf(RespuestaFueraDeContrato.class);
        dueno.responde(404, "");
        assertThatThrownBy(() -> aportes.abiertas(DESDE, HASTA, null, 60, CORRELACION))
                .isInstanceOf(RespuestaFueraDeContrato.class);
    }
}
