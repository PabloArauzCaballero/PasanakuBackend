package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.AporteCobrado;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.GrupoTerminado;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.Retirado;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-215 · el cierre que espera, el que se vuelve a mirar y el que no cuadra. Datos sinteticos. */
class CU215CierreQueSeRetomaTest extends BaseDeReparto {

    @Test
    @DisplayName(
            "Dado un aviso que llega antes que el asiento de una entrega · Cuando se procesa · Entonces no se paga nada, Tesorería ve que espera, y se retoma solo cuando el asiento llega")
    void faltaElAsiento() {
        var a = aporte("1000.00");
        var c = new Ciclo(a, companero(a), companero(a), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        for (Aporte p : java.util.List.of(c.a(), c.b(), c.c())) {
            procesar(cobrado(p, "100.00"));
        }
        entregar(entrega(c.entregaA(), a.grupo(), "300.00", "0.00"));
        for (int i = 0; i < 2; i++) {
            procesar(cobrado(c.a(), "100.00"));
            procesar(cobrado(c.b(), "100.00"));
        }

        assertThat(repartir(aviso(c, "100.00")).pagados()).isZero();
        assertThat(reintentar(a.grupo())).isZero();
        assertThat(cierresEn(a.grupo())).containsExactly("FALTA_EL_ASIENTO_DE_UNA_ENTREGA/0.00");

        entregar(entrega(c.entregaB(), a.grupo(), "200.00", "0.00"));
        assertThat(reintentar(a.grupo())).isEqualTo(2);
        assertThat(cierresEn(a.grupo())).isEmpty();
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "Dada una cuota de quien se fue que se debita cuando el grupo ya se repartió · Cuando se vuelve a mirar el grupo · Entonces también se le devuelve, una sola vez")
    void cuotaTardia() {
        var c = cicloConRetiro();
        repartir(aviso(c, "100.00"));
        BigDecimal antes = saldoDelLibro(c.c().billetera());
        procesar(cobrado(c.c(), "100.00"));

        assertThat(reintentar(c.a().grupo())).isEqualTo(1);
        assertThat(reintentar(c.a().grupo())).isZero();

        assertThat(saldoDelLibro(c.c().billetera())).isEqualByComparingTo(antes);
        assertThat(saldoDelLibro(c.a().billeteraDelGrupo())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "Dado un grupo terminado al que le entra plata que no es de nadie · Cuando se vuelve a mirar · Entonces Tesorería lo ve con su importe")
    void plataSinDueno() {
        var c = cicloConRetiro();
        repartir(aviso(c, "100.00"));
        procesar(cobrado(c.a(), "70.00"));

        reintentar(c.a().grupo());

        assertThat(cierresEn(c.a().grupo())).containsExactly("QUEDA_PLATA_SIN_DUENO/70.00");
    }

    @Test
    @DisplayName(
            "Dado un grupo que terminó con el pago de un turno devuelto por el banco · Cuando Tesorería mira los cierres · Entonces ve que hay que pagarlo de nuevo o confirmar de quién es, y al pagarlo todos cobran")
    void unaDevueltaConDuenoFrenaALosDemas() {
        var c = cicloConRetiro();
        UUID grupo = c.a().grupo();
        devolver(devolucion(c.entregaA(), grupo, 1, "300.00", "0.00"));

        assertThat(repartir(aviso(c, "100.00")).pagados()).isZero();
        assertThat(cierresEn(grupo)).containsExactly("FALTA_PAGAR_UNA_ENTREGA_DEVUELTA/0.00");

        entregar(pago(c.entregaA(), grupo, 2, "300.00", "0.00"));
        assertThat(reintentar(grupo)).isEqualTo(2);
        assertThat(cierresEn(grupo)).isEmpty();

        // Tambien si el banco devuelve con el grupo ya repartido, aunque nadie mas espere.
        devolver(devolucion(c.entregaA(), grupo, 2, "300.00", "0.00"));
        reintentar(grupo);
        assertThat(cierresEn(grupo)).containsExactly("FALTA_PAGAR_UNA_ENTREGA_DEVUELTA/0.00");
    }

    @Test
    @DisplayName(
            "Dado un cierre que espera que se resuelva una entrega devuelta · Cuando grupos avisa que esa entrega no se hace de nuevo · Entonces Tesorería deja de verla como por pagar, y lo que sobre figura sin dueño")
    void laQueNoSeHaceDeNuevoNoEstaPorPagar() {
        var c = cicloConRetiro();
        UUID grupo = c.a().grupo();
        UUID entregaC = UUID.randomUUID();
        entregar(entrega(entregaC, grupo, "200.00", "0.00"));
        procesar(cobrado(c.a(), "50.00"));
        devolver(devolucion(entregaC, grupo, 1, "200.00", "0.00"));
        var aviso = aviso(c, "100.00");
        repartir(aviso);
        assertThat(cierresEn(grupo)).containsExactly("FALTA_PAGAR_UNA_ENTREGA_DEVUELTA/0.00");

        repartir(new GrupoTerminado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                grupo,
                aviso.bolsa(),
                aviso.turnos(),
                aviso.retirados(),
                java.util.List.of(entregaC)));

        assertThat(cierresEn(grupo)).containsExactly("QUEDA_PLATA_SIN_DUENO/50.00");
    }

    private java.util.List<String> cierresEn(UUID grupo) {
        var ctx = operadorDe(fixtura.usuario());
        var vistos = new java.util.ArrayList<String>();
        Optional<UUID> desde = Optional.empty();
        do {
            var cursor = desde;
            var pagina = conRolReal(() -> consultas.cierresPorRevisar(cursor, 100, "127.0.0.1", ctx));
            pagina.items().stream()
                    .filter(x -> x.grupoId().equals(grupo))
                    .forEach(
                            x -> vistos.add(x.motivo() + "/" + x.queda().monto().setScale(2)));
            desde = pagina.proximo();
        } while (desde.isPresent());
        return vistos;
    }

    @Test
    @DisplayName(
            "Dado quien se fue de un grupo, volvió a entrar y cobró su turno · Cuando el grupo termina · Entonces no se le devuelve lo que puso al volver, y a quien se fue sin cobrar sí")
    void seFueVolvioYCobro() {
        var c = cicloConRetiro();
        var deB = saldoDelLibro(c.b().billetera());
        var deC = saldoDelLibro(c.c().billetera());
        var base = aviso(c, "100.00");
        // B ya habia estado: su primera participacion se fue sin poner nada, y sale primera.
        repartir(conOtroRetirado(base, c.b().deVuelta(), true));

        assertThat(saldoDelLibro(c.b().billetera()).subtract(deB)).isEqualByComparingTo("100.00");
        assertThat(saldoDelLibro(c.c().billetera()).subtract(deC)).isEqualByComparingTo("100.00");
        assertThat(saldoDelLibro(c.a().billeteraDelGrupo())).isEqualByComparingTo("0.00");
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.reparto_del_cierre WHERE grupo_id = ?", c.a().grupo()))
                .isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dado quien se fue de un grupo dos veces, y puso plata las dos · Cuando el grupo termina · Entonces se le devuelve lo de cada vez, una sola vez")
    void seFueDosVeces() {
        var c = cicloConRetiro();
        var deC = saldoDelLibro(c.c().billetera());
        var segunda = c.c().deVuelta();
        procesar(cobrado(segunda, "50.00"));
        var g = conOtroRetirado(aviso(c, "100.00"), segunda, false);

        repartir(g);
        reintentar(c.a().grupo());

        assertThat(saldoDelLibro(c.c().billetera()).subtract(deC)).isEqualByComparingTo("100.00");
        assertThat(saldoDelLibro(c.a().billeteraDelGrupo())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "compensa: un aporte de antes, que no dice su participación, se devuelve si esa persona tuvo una sola; con dos queda a la vista de Tesorería")
    void aporteDeAntes() {
        for (boolean dosVeces : new boolean[] {false, true}) {
            var c = cicloConRetiro();
            procesar(sinParticipacion(cobrado(c.c(), "30.00")));
            var deC = saldoDelLibro(c.c().billetera());
            var base = aviso(c, "130.00");
            repartir(dosVeces ? conOtroRetirado(base, c.c().deVuelta(), false) : base);

            assertThat(saldoDelLibro(c.c().billetera()).subtract(deC))
                    .isEqualByComparingTo(dosVeces ? "100.00" : "130.00");
            assertThat(cierresEn(c.a().grupo())).hasSize(dosVeces ? 1 : 0).allSatisfy(x -> assertThat(x)
                    .contains("QUEDA_PLATA_SIN_DUENO"));
        }
    }

    private static AporteCobrado sinParticipacion(AporteCobrado a) {
        return new AporteCobrado(
                a.eventoId(),
                a.correlationId(),
                a.pagoId(),
                a.obligacionId(),
                a.grupoId(),
                a.usuarioId(),
                a.monto(),
                a.canal(),
                a.tipo());
    }

    private static GrupoTerminado conOtroRetirado(GrupoTerminado g, Aporte quien, boolean primero) {
        var retirados = new java.util.ArrayList<>(g.retirados());
        retirados.add(
                primero ? 0 : retirados.size(),
                new Retirado(
                        UUID.randomUUID(), quien.participante(), quien.usuario(), bs("0.00"), Optional.of(bs("0.00"))));
        return new GrupoTerminado(
                g.eventoId(), g.correlationId(), g.grupoId(), g.bolsa(), g.turnos(), List.copyOf(retirados), List.of());
    }
}
