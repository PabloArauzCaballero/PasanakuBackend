package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.GrupoTerminado;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-215 · lo que queda en la billetera del grupo al terminar vuelve a la gente. Datos sinteticos. */
class CU215RepartoDelCierreTest extends BaseDeReparto {

    @Test
    @DisplayName(
            "Dado un grupo de tres con cuotas de Bs 100 donde alguien se fue después de pagar una · Cuando termina · Entonces quien cobró Bs 200 recibe Bs 100, quien se fue recibe Bs 100 y el grupo queda en cero")
    void elGrupoQuedaEnCero() {
        var c = cicloConRetiro();
        BigDecimal grupos = saldoDelMayor(MAPEO.get("SALDO_GRUPOS.BOB"));
        BigDecimal usuarios = saldoDelMayor(MAPEO.get("SALDO_USUARIOS.BOB"));
        BigDecimal deB = saldoDelLibro(c.b().billetera());
        BigDecimal deC = saldoDelLibro(c.c().billetera());
        assertThat(saldoDelLibro(c.a().billeteraDelGrupo())).isEqualByComparingTo("200.00");

        var salida = repartir(aviso(c, "100.00"));

        assertThat(salida.anotados()).isEqualTo(2);
        assertThat(salida.pagados()).isEqualTo(2);
        assertThat(saldoDelLibro(c.a().billeteraDelGrupo())).isEqualByComparingTo("0.00");
        assertThat(saldoDelLibro(c.b().billetera()).subtract(deB)).isEqualByComparingTo("100.00");
        assertThat(saldoDelLibro(c.c().billetera()).subtract(deC)).isEqualByComparingTo("100.00");
        assertThat(saldoDelMayor(MAPEO.get("SALDO_GRUPOS.BOB")).subtract(grupos))
                .isEqualByComparingTo("-200.00");
        assertThat(saldoDelMayor(MAPEO.get("SALDO_USUARIOS.BOB")).subtract(usuarios))
                .isEqualByComparingTo("200.00");
        assertThat(asientosDelReparto(c.a().grupo()))
                .as("cada pago con su asiento, y el asiento cuadra")
                .isEqualTo(2);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.reparto_pagado' AND payload->>'grupoId' = ?::text",
                        c.a().grupo()))
                .isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dado un grupo que terminó sin que nadie se fuera · Cuando llega su aviso · Entonces no hay nada que repartir")
    void nadieSeFue() {
        var a = aporte("1000.00");
        var b = companero(a);
        procesar(cobrado(a, "100.00"));
        procesar(cobrado(b, "100.00"));
        UUID entrega = UUID.randomUUID();
        entregar(entrega(entrega, a.grupo(), "200.00", "0.00"));
        var c = new Ciclo(a, b, b, entrega, entrega, UUID.randomUUID());
        var base = aviso(c, "0.00");
        var salida = repartir(new GrupoTerminado(
                base.eventoId(),
                base.correlationId(),
                a.grupo(),
                bs("200.00"),
                base.turnos().subList(0, 1),
                List.of()));

        assertThat(salida.nuevo()).isTrue();
        assertThat(salida.anotados()).isZero();
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
    }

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
            "Dado un grupo al que no le alcanza la plata · Cuando se reparte · Entonces primero se completa la bolsa y la devolución queda pendiente, y se paga una sola vez cuando la plata llega")
    void noAlcanza() {
        var c = cicloConRetiro();
        // Sale plata del grupo por otro lado: quedan 150 para pagar 100 y 100.
        entregar(entrega(UUID.randomUUID(), c.a().grupo(), "50.00", "0.00"));

        assertThat(repartir(aviso(c, "100.00")).pagados()).isEqualTo(1);
        assertThat(estadoDe(c.entregaB())).isEqualTo("PAGADO");
        assertThat(estadoDe(c.solicitud())).isEqualTo("PENDIENTE:SIN_PLATA_EN_EL_GRUPO");
        assertThat(saldoDelLibro(c.a().billeteraDelGrupo())).isEqualByComparingTo("50.00");
        assertThat(reintentar(c.a().grupo())).isZero();

        procesar(cobrado(c.a(), "50.00"));
        assertThat(reintentar(c.a().grupo())).isEqualTo(1);
        assertThat(reintentar(c.a().grupo())).isZero();
        assertThat(estadoDe(c.solicitud())).isEqualTo("PAGADO");
        assertThat(saldoDelLibro(c.a().billeteraDelGrupo())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "Dado alguien sin billetera donde recibir · Cuando se reparte · Entonces su pago queda pendiente con su motivo y los demás cobran")
    void sinBilletera() {
        var c = cicloConRetiro();
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET estado = 'BLOQUEADA_AUTORIDAD' WHERE id = ?",
                c.b().billetera());

        assertThat(repartir(aviso(c, "100.00")).pagados()).isEqualTo(1);

        assertThat(estadoDe(c.entregaB())).isEqualTo("PENDIENTE:SIN_BILLETERA");
        assertThat(estadoDe(c.solicitud())).isEqualTo("PAGADO");
        assertThat(saldoDelLibro(c.a().billeteraDelGrupo())).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName(
            "Dado quien se retiró debiendo una parte · Cuando se calcula su devolución · Entonces recibe lo menor entre lo que dice el libro y lo que calculó grupos")
    void elMenorDeLosDos() {
        var debiendo = cicloConRetiro();
        BigDecimal antes = saldoDelLibro(debiendo.c().billetera());
        repartir(aviso(debiendo, "60.00"));
        assertThat(saldoDelLibro(debiendo.c().billetera()).subtract(antes)).isEqualByComparingTo("60.00");

        var inflado = cicloConRetiro();
        BigDecimal previo = saldoDelLibro(inflado.c().billetera());
        repartir(aviso(inflado, "900.00"));
        assertThat(saldoDelLibro(inflado.c().billetera()).subtract(previo)).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("Dada una persona con un reparto · Cuando otra consulta los suyos · Entonces no lo ve")
    void ajeno() {
        var c = cicloConRetiro();
        repartir(aviso(c, "100.00"));
        String consulta = "SELECT count(*) FROM nucleo_financiero.reparto_del_cierre WHERE grupo_id = ?";
        assertThat(cuentaComo(c.b().usuario(), consulta, c.a().grupo())).isEqualTo(1);
        assertThat(cuentaComo(c.a().usuario(), consulta, c.a().grupo())).isZero();
    }

    @Test
    @DisplayName("evento duplicado: el mismo aviso, y otro aviso del mismo cierre, no pagan otra vez")
    void unaSolaVez() {
        var c = cicloConRetiro();
        var aviso = aviso(c, "100.00");
        repartir(aviso);

        assertThat(repartir(aviso).nuevo()).isFalse();
        var otro = repartir(aviso(c, "100.00"));

        assertThat(otro.nuevo()).isTrue();
        assertThat(otro.anotados() + otro.pagados()).isZero();
        assertThat(asientosDelReparto(c.a().grupo())).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "rechaza: R-BIL-50, la base no admite un segundo pago por la misma entrega ni uno pagado sin su transaccion")
    void laBaseLoSostiene() {
        var c = cicloConRetiro();
        repartir(aviso(c, "100.00"));
        String copia =
                """
                INSERT INTO nucleo_financiero.reparto_del_cierre
                    (grupo_id, tipo, referencia_id, participante_id, usuario_id, orden, monto, moneda, estado)
                SELECT grupo_id, tipo, %s, participante_id, usuario_id, orden, monto, moneda, '%s'
                  FROM nucleo_financiero.reparto_del_cierre WHERE referencia_id = ?
                """;
        assertThat(catchThrowable(
                        () -> dslFixtura.execute(copia.formatted("referencia_id", "PENDIENTE"), c.entregaB())))
                .hasStackTraceContaining("uq_reparto_del_cierre_referencia");
        assertThat(catchThrowable(
                        () -> dslFixtura.execute(copia.formatted("gen_random_uuid()", "PAGADO"), c.entregaB())))
                .hasStackTraceContaining("ck_reparto_del_cierre_pagado");
    }

    @Test
    @DisplayName("concurrencia: dos vueltas a la vez pagan cada parte una sola vez")
    void dosALaVez() {
        for (int i = 0; i < 10; i++) {
            var c = cicloConRetiro();
            entregar(entrega(UUID.randomUUID(), c.a().grupo(), "150.00", "0.00"));
            assertThat(repartir(aviso(c, "100.00")).pagados()).isZero();
            procesar(cobrado(c.a(), "150.00"));

            var vueltas = Stream.of(1, 2)
                    .map(n -> CompletableFuture.supplyAsync(() -> reintentar(c.a().grupo())))
                    .toList();

            assertThat(vueltas.stream().mapToInt(CompletableFuture::join).sum()).isEqualTo(2);
            assertThat(saldoDelLibro(c.a().billeteraDelGrupo())).isEqualByComparingTo("0.00");
        }
    }

    @Test
    @DisplayName("compensa: un aporte reembolsado a quien se fue no se le devuelve otra vez")
    void yaReembolsado() {
        var c = cicloConRetiro();
        var extra = cobrado(c.c(), "100.00");
        procesar(extra);
        transaccion.execute(t -> reembolsos.procesar(reembolso(extra, "100.00")));
        BigDecimal antes = saldoDelLibro(c.c().billetera());

        repartir(aviso(c, "900.00"));

        assertThat(saldoDelLibro(c.c().billetera()).subtract(antes)).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("rls: cada persona lee lo suyo por la consulta, y Tesoreria lo pendiente de todos dejando rastro")
    void lecturas() {
        var c = cicloConRetiro();
        entregar(entrega(UUID.randomUUID(), c.a().grupo(), "50.00", "0.00"));
        repartir(aviso(c, "100.00"));

        var deB = conRolReal(() -> consultas.mios(Optional.empty(), 20, contextoDe(c.b().usuario())));
        assertThat(deB.items()).singleElement().satisfies(p -> assertThat(p.estado())
                .isEqualTo("PAGADO"));
        assertThat(conRolReal(() -> consultas.mios(Optional.empty(), 20, contextoDe(c.a().usuario())))
                        .items())
                .isEmpty();

        UUID tesorera = fixtura.usuario();
        var vistos = new java.util.ArrayList<UUID>();
        Optional<UUID> desde = Optional.empty();
        do {
            var cursor = desde;
            var pagina = conRolReal(() -> consultas.porRevisar(cursor, 1, "127.0.0.1", operadorDe(tesorera)));
            pagina.items().forEach(p -> vistos.add(p.usuarioId()));
            desde = pagina.proximo();
        } while (desde.isPresent());
        assertThat(vistos).contains(c.c().usuario()).doesNotContain(c.b().usuario());
        assertThat(contar(
                        "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?",
                        tesorera,
                        c.c().usuario()))
                .isEqualTo(1);
    }

    private static long cuentaComo(UUID usuario, String consulta, UUID grupo) {
        return conRolReal(() -> new Datos(dsl)
                .conContexto(
                        ContextoSesion.de(usuario, "participante", new Traza("prueba-rls")),
                        d -> d.fetchOne(consulta, grupo).get(0, Long.class)));
    }

    private int asientosDelReparto(UUID grupo) {
        return contar(
                """
                SELECT count(*) FROM nucleo_financiero.reparto_del_cierre r
                  JOIN nucleo_financiero.transaccion_billetera t ON t.id = r.transaccion_id
                  JOIN nucleo_financiero.asiento_contable a ON a.id = t.asiento_contable_id
                 WHERE r.grupo_id = ? AND a.origen_id = t.id
                   AND (SELECT sum(debe) = sum(haber) AND sum(debe) = r.monto
                          FROM nucleo_financiero.movimiento_contable WHERE asiento_id = a.id)
                """,
                grupo);
    }
}
