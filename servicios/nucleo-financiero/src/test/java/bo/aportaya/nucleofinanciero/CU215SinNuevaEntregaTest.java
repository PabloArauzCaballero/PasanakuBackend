package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.GrupoTerminado;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.Retirado;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.TurnoCobrado;
import bo.aportaya.nucleofinanciero.consumo.ConsumidorDeRepartoKafka;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-215 · una entrega que el banco devolvio y no se hace de nuevo: quien la cobro se habia retirado antes. {@code grupos} lo dice
 * con {@code sinNuevaEntrega}, y su plata entra al reparto. La otra mitad del pacto es {@code CU65RepartoConDevueltaTest}.
 */
class CU215SinNuevaEntregaTest extends BaseDeReparto {

    private static final String PACTO = "contratos/pactos/grupos-nucleo-financiero-reparto-del-cierre.json";

    /** {@code c} puso Bs 100 y se fue; igual se le pagaron Bs 200 de su turno. */
    private record Caso(Ciclo ciclo, UUID entregaC, BigDecimal deB, BigDecimal deC) {}

    private Caso caso() {
        var c = cicloConRetiro();
        var entregaC = UUID.randomUUID();
        entregar(entrega(entregaC, c.a().grupo(), "200.00", "0.00"));
        return new Caso(c, entregaC, saldoDelLibro(c.b().billetera()), saldoDelLibro(c.c().billetera()));
    }

    private void vuelve(Caso k) {
        devolver(devolucion(k.entregaC(), k.ciclo().a().grupo(), 1, "200.00", "0.00"));
    }

    private BigDecimal enElGrupo(Caso k) {
        return saldoDelLibro(k.ciclo().a().billeteraDelGrupo());
    }

    private void cadaUnoLoSuyo(Caso k) {
        assertThat(saldoDelLibro(k.ciclo().b().billetera()).subtract(k.deB()))
                .as("lo que faltaba de su bolsa")
                .isEqualByComparingTo("100.00");
        assertThat(saldoDelLibro(k.ciclo().c().billetera()).subtract(k.deC()))
                .as("lo que aporto quien se fue, una sola vez")
                .isEqualByComparingTo("100.00");
    }

    private static GrupoTerminado con(GrupoTerminado g, List<TurnoCobrado> turnos, List<UUID> sinNuevaEntrega) {
        return new GrupoTerminado(
                UUID.randomUUID(), UUID.randomUUID(), g.grupoId(), g.bolsa(), turnos, g.retirados(), sinNuevaEntrega);
    }

    /** El ejemplo del pacto, el mismo que produce {@code grupos}, con los identificadores de este caso. */
    private static ConsumerRecord<String, String> ejemploDelPacto(Caso k) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        var c = k.ciclo();
        String carga = new ObjectMapper()
                .readTree(p.resolve(PACTO).toFile())
                .get("ejemplo")
                .toString()
                .replace("e2150000-0000-4000-8000-000000000001", c.a().grupo().toString())
                .replace("e2150000-0000-4000-8000-000000000021", c.entregaA().toString())
                .replace("e2150000-0000-4000-8000-000000000022", c.entregaB().toString())
                .replace("e2150000-0000-4000-8000-000000000023", k.entregaC().toString())
                .replace("e2150000-0000-4000-8000-000000000041", c.a().usuario().toString())
                .replace("e2150000-0000-4000-8000-000000000042", c.b().usuario().toString())
                .replace("e2150000-0000-4000-8000-000000000043", c.c().usuario().toString())
                .replace("e2150000-0000-4000-8000-000000000051", c.solicitud().toString())
                .replace(
                        "e2150000-0000-4000-8000-000000000033",
                        c.c().participante().toString());
        var registro = new ConsumerRecord<>("aportaya.grupos.reparto_del_cierre", 0, 0L, "clave", carga);
        for (String cabecera : new String[] {"event_id", "correlation_id"}) {
            registro.headers().add(cabecera, UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        }
        return registro;
    }

    @Test
    @DisplayName(
            "Dado quien se fue sin cobrar y a quien igual se le pagó · Cuando el banco devuelve ese pago y el grupo termina · Entonces esa plata se reparte, y quien se fue recibe lo que aportó una sola vez")
    void seReparte() throws IOException {
        var k = caso();
        vuelve(k);
        var registro = ejemploDelPacto(k);

        for (int vez = 0; vez < 2; vez++) {
            conRolReal(() -> {
                new ConsumidorDeRepartoKafka(anotar).alRecibir(registro);
                return null;
            });
        }
        reintentar(k.ciclo().a().grupo());

        cadaUnoLoSuyo(k);
        assertThat(enElGrupo(k)).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "fuera de orden: el aviso llega antes que el contra-asiento de esa entrega; no se reparte nada hasta que la plata vuelve, y se retoma solo")
    void antesDelContraAsiento() {
        var k = caso();
        var aviso = aviso(k.ciclo(), "100.00");
        procesar(cobrado(k.ciclo().a(), "50.00"));

        var salida = repartir(con(aviso, aviso.turnos(), List.of(k.entregaC())));

        assertThat(salida.anotados() + salida.pagados()).isZero();
        assertThat(texto("SELECT estado FROM nucleo_financiero.cierre_de_grupo WHERE grupo_id = ?", aviso.grupoId()))
                .isEqualTo("ESPERA_ENTREGAS");

        vuelve(k);
        assertThat(reintentar(aviso.grupoId())).isEqualTo(2);
        cadaUnoLoSuyo(k);
        assertThat(enElGrupo(k)).as("lo que se debito de mas").isEqualByComparingTo("50.00");
    }

    @Test
    @DisplayName(
            "Dado un grupo que ya terminó con ese turno cobrado · Cuando el banco devuelve el pago y grupos avisa que no se hace de nuevo · Entonces su bolsa ya no se completa, y cada uno recibe lo suyo una sola vez")
    void despuesDelCierre() {
        var k = caso();
        UUID grupo = k.ciclo().a().grupo();
        var aviso = aviso(k.ciclo(), "100.00");
        var conC = new ArrayList<>(aviso.turnos());
        conC.add(new TurnoCobrado(
                3, k.entregaC(), k.ciclo().c().participante(), k.ciclo().c().usuario()));
        repartir(new GrupoTerminado(
                UUID.randomUUID(), UUID.randomUUID(), grupo, aviso.bolsa(), conC, List.of(), List.of()));
        assertThat(estadoDe(k.entregaC())).isEqualTo("PENDIENTE:SIN_PLATA_EN_EL_GRUPO");
        vuelve(k);
        assertThat(reintentar(grupo))
                .as("todavia se guarda para pagarla de nuevo")
                .isZero();

        repartir(con(aviso, aviso.turnos(), List.of(k.entregaC())));
        repartir(con(aviso, aviso.turnos(), List.of(k.entregaC())));
        reintentar(grupo);

        assertThat(estadoDe(k.entregaC())).isEqualTo("ANULADO");
        cadaUnoLoSuyo(k);
        assertThat(enElGrupo(k)).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "Dado quien ya recibió lo que faltaba de esa bolsa · Cuando el banco devuelve el pago y no se hace de nuevo · Entonces eso se descuenta de lo que aportó, y lo que sobra queda a la vista de Tesorería")
    void yaHabiaRecibido() {
        var k = caso();
        UUID grupo = k.ciclo().a().grupo();
        procesar(cobrado(k.ciclo().a(), "200.00"));
        var aviso = aviso(k.ciclo(), "100.00");
        var conC = new ArrayList<>(aviso.turnos());
        conC.add(new TurnoCobrado(
                3, k.entregaC(), k.ciclo().c().participante(), k.ciclo().c().usuario()));
        repartir(new GrupoTerminado(
                UUID.randomUUID(), UUID.randomUUID(), grupo, aviso.bolsa(), conC, List.of(), List.of()));
        assertThat(estadoDe(k.entregaC())).isEqualTo("PAGADO");
        vuelve(k);

        repartir(con(aviso, aviso.turnos(), List.of(k.entregaC())));

        cadaUnoLoSuyo(k);
        assertThat(texto("SELECT queda_sin_dueno FROM nucleo_financiero.cierre_de_grupo WHERE grupo_id = ?", grupo))
                .isEqualTo("200.00");
    }

    @Test
    @DisplayName(
            "Dado quien se fue debiendo y ya recibió lo suyo · Cuando llega otro aviso y una cuota suya que se debitó tarde · Entonces esa cuota vuelve entera, una sola vez, sin descontar de nuevo la deuda")
    void segundoAvisoConAlguienYaLiquidado() {
        var c = cicloConRetiro();
        UUID grupo = c.a().grupo();
        BigDecimal deB = saldoDelLibro(c.b().billetera());
        BigDecimal deC = saldoDelLibro(c.c().billetera());
        var deudor = new Retirado(
                c.solicitud(), c.c().participante(), c.c().usuario(), bs("70.00"), Optional.of(bs("30.00")));
        var primero = aviso(c, "70.00");
        repartir(new GrupoTerminado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                grupo,
                primero.bolsa(),
                primero.turnos(),
                List.of(deudor),
                List.of()));
        assertThat(saldoDelLibro(c.c().billetera()).subtract(deC)).isEqualByComparingTo("70.00");

        // A quien cobro el segundo turno tampoco se le paga de nuevo, y otra cuota de quien ya se liquido entra tarde.
        devolver(devolucion(c.entregaB(), grupo, 1, "200.00", "0.00"));
        procesar(cobrado(c.c(), "50.00"));
        var otro = new Retirado(
                UUID.randomUUID(), c.b().participante(), c.b().usuario(), bs("300.00"), Optional.of(bs("0.00")));
        var segundo = new GrupoTerminado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                grupo,
                primero.bolsa(),
                primero.turnos().subList(0, 1),
                List.of(deudor, otro),
                List.of(c.entregaB()));
        repartir(segundo);
        repartir(conOtroId(segundo));
        reintentar(grupo);

        assertThat(saldoDelLibro(c.c().billetera()).subtract(deC))
                .as("los 70 y su cuota tardia, menos lo que salio por ella")
                .isEqualByComparingTo("70.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.reparto_del_cierre WHERE grupo_id = ? AND participante_id = ? AND estado = 'PAGADO'",
                        grupo,
                        c.c().participante()))
                .isEqualTo(2);
        assertThat(saldoDelLibro(c.b().billetera()).subtract(deB))
                .as("100 de su bolsa y 200 de lo que aporto")
                .isEqualByComparingTo("300.00");
        assertThat(texto("SELECT queda_sin_dueno FROM nucleo_financiero.cierre_de_grupo WHERE grupo_id = ?", grupo))
                .as("la deuda, una sola vez")
                .isEqualTo("30.00");
    }

    private static String texto(String sql, UUID id) {
        return String.valueOf(dslFixtura.fetchValue(sql, id));
    }
}
