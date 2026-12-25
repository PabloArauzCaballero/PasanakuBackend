package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.DespacharRetiros;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

/** CU-11 · el retiro entero por HTTP y con el rol real: pedirlo, despacharlo, que termine, su asiento y su reversa. */
class CU11RetiroDePuntaAPuntaTest extends BaseConRolReal {

    @Autowired
    private DespacharRetiros despacho;

    @Autowired
    private CU14ReversarTransaccion reversos;

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private Http simular(UUID quien, UUID orden, String resultado) {
        return enviar(
                quien,
                "/pagos-de-prueba/retiros/" + orden + "/desembolso",
                UUID.randomUUID(),
                "{\"resultado\":\"" + resultado + "\"}");
    }

    private UUID transaccionDe(UUID orden) {
        return dslFixtura
                .fetchOne("SELECT transaccion_id FROM nucleo_financiero.orden_retiro WHERE id = ?", orden)
                .get(0, UUID.class);
    }

    private int ordenes() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?", billetera);
    }

    @Autowired
    private org.jooq.DSLContext delServicio;

    @Test
    @DisplayName("el arnes: el servicio se conecta con el rol real, que no es duenio ni saltea la politica de fila")
    void conElRolReal() {
        var rol = delServicio.fetchOne(
                "SELECT current_user::text, rolsuper, rolbypassrls FROM pg_roles WHERE rolname = current_user");
        assertThat(rol.get(0)).isEqualTo("svc_nucleo_financiero");
        assertThat(rol.get(1)).isEqualTo(false);
        assertThat(rol.get(2)).isEqualTo(false);
    }

    @Test
    @DisplayName("correcto · se pide, sale sola al proveedor, se paga y deja su asiento; repetir no paga dos veces")
    void hastaPagada() {
        UUID orden = retiroPedido("300.00");
        assertThat(saldos(billetera)).isEqualTo("700.00/300.00");

        assertThat(despacho.correr(sistema()).enProceso()).isEqualTo(1);
        assertThat(despacho.correr(sistema()).enProceso()).isEqualTo(1);
        var enCamino =
                pedir(persona, "/billetera/" + billetera + "/retiros/" + orden).json();
        assertThat(enCamino.path("estado").asText()).isEqualTo("EN_PROCESO");
        assertThat(enCamino.has("resueltoEn") && !enCamino.path("resueltoEn").isNull())
                .isFalse();

        var pagada = simular(persona, orden, "PAGADO");
        assertThat(pagada.estado()).as(pagada.crudo()).isEqualTo(200);
        assertThat(pagada.json().path("estado").asText()).isEqualTo("PAGADA");
        assertThat(pagada.json().path("destino").path("enmascarado").asText()).isEqualTo("****4321");
        assertThat(saldos(billetera)).isEqualTo("700.00/0.00");

        UUID transaccion = transaccionDe(orden);
        assertThat(asientoDe(transaccion))
                .containsExactly("PASIVO debe=300.00 haber=0.00 BOB", "ACTIVO debe=0.00 haber=300.00 BOB");
        System.out.println("E1 ASIENTO retiro 300.00 " + asientoDe(transaccion));

        // Idempotencia: el mismo final y otra corrida del despacho no escriben nada mas.
        assertThat(simular(persona, orden, "PAGADO").estado()).isEqualTo(200);
        assertThat(despacho.correr(sistema())).isEqualTo(new DespacharRetiros.Corrida(0, 0, 0));
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera WHERE origen_id = ?", orden))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.asiento_contable WHERE origen_id = ?",
                        transaccion))
                .isEqualTo(1);
        System.out.println("E1 IDEMPOTENCIA retiro transacciones=1 asientos=1 saldo=" + saldos(billetera));
        var otroFinal = simular(persona, orden, "RECHAZADO");
        assertThat(otroFinal.estado()).isEqualTo(422);
        assertThat(otroFinal.codigo()).isEqualTo("AP-CU11-19");
    }

    @Test
    @DisplayName("limite · el proveedor rechaza: el saldo vuelve entero y no queda ni movimiento ni asiento")
    void rechazada() {
        UUID orden = retiroPedido("1000.00");
        assertThat(saldos(billetera)).isEqualTo("0.00/1000.00");

        var fin = simular(persona, orden, "RECHAZADO");

        assertThat(fin.json().path("estado").asText()).as(fin.crudo()).isEqualTo("RECHAZADA");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(transaccionDe(orden)).isNull();
    }

    @Test
    @DisplayName("la misma clave devuelve la misma orden aunque la cuenta de cobro ya no se pueda consultar")
    void mismaClave() {
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();
        String evidencia = evidencia(destino, "100.00", clave);
        var primera = retirar(destino, "100.00", clave, evidencia);
        otros.contesta("/cuentas-bancarias/mia", 500, "{}");

        var segunda = retirar(destino, "100.00", clave, evidencia);

        assertThat(segunda.estado()).as(segunda.crudo()).isEqualTo(201);
        assertThat(segunda.json().path("ordenRetiroId"))
                .isEqualTo(primera.json().path("ordenRetiroId"));
        assertThat(ordenes()).isEqualTo(1);
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");
    }

    @ParameterizedTest(name = "{0} -> {4}")
    @CsvSource({
        "sin verificar, PENDIENTE, BOB, , AP-CU11-03",
        "rechazada, RECHAZADA, BOB, , AP-CU11-03",
        "en revision, EN_REVISION, BOB, , AP-CU11-03",
        "en espera de seguridad, VERIFICADA, BOB, FUTURO, AP-CU11-03",
        "en otra moneda, VERIFICADA, USD, , AP-CU11-04"
    })
    @DisplayName("invalido · la cuenta de cobro no esta lista: no retiene ni gasta la evidencia")
    void cuentaNoLista(String caso, String estado, String moneda, String desde, String codigo) {
        UUID destino = cuentaDeCobro(
                estado,
                moneda,
                desde == null ? null : OffsetDateTime.now().plusMinutes(1).toString());
        UUID clave = UUID.randomUUID();

        var r = retirar(destino, "100.00", clave, evidencia(destino, "100.00", clave));

        assertThat(r.estado()).as(r.crudo()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo(codigo);
        assertThat(ordenes()).isZero();
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.evidencia_mfa_consumida WHERE usuario_id = ?",
                        persona))
                .isZero();
    }

    @Test
    @DisplayName("invalido · hacia una cuenta que no es la de cobro propia, o sin ninguna registrada: AP-CU11-04")
    void cuentaAjena() {
        cuentaDeCobroLista();
        UUID ajena = UUID.randomUUID();
        UUID clave = UUID.randomUUID();
        assertThat(retirar(ajena, "100.00", clave, evidencia(ajena, "100.00", clave))
                        .codigo())
                .isEqualTo("AP-CU11-04");
        // Un instrumento viejo y verificado de la misma persona tampoco sirve: solo la cuenta de cobro.
        UUID viejo = custodia.instrumentoDestino(persona, true, true, null);
        assertThat(retirar(viejo, "100.00", clave, evidencia(viejo, "100.00", clave))
                        .codigo())
                .isEqualTo("AP-CU11-04");
        otros.contesta("/cuentas-bancarias/mia", 200, "{\"cuenta\":null}");
        assertThat(retirar(ajena, "100.00", clave, evidencia(ajena, "100.00", clave))
                        .codigo())
                .isEqualTo("AP-CU11-04");
        assertThat(ordenes()).isZero();
    }

    @Test
    @DisplayName("invalido · entregas caido, lento, sin permiso o con un cuerpo incompleto: AP-CU11-18 y nada retenido")
    void entregasNoContesta() {
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();
        String evidencia = evidencia(destino, "100.00", clave);
        otros.tarda("/cuentas-bancarias/mia", 900);
        assertThat(retirar(destino, "100.00", clave, evidencia).codigo()).isEqualTo("AP-CU11-18");
        for (int estado : new int[] {500, 503, 401, 403}) {
            otros.contesta("/cuentas-bancarias/mia", estado, "{}");
            assertThat(retirar(destino, "100.00", clave, evidencia).codigo()).isEqualTo("AP-CU11-18");
        }
        // 5.1.0 no traia moneda: sin ella no se decide.
        otros.contesta(
                "/cuentas-bancarias/mia",
                200,
                "{\"cuenta\":{\"cuentaId\":\"" + destino
                        + "\",\"numeroEnmascarado\":\"****4321\",\"estado\":\"VERIFICADA\"}}");
        assertThat(retirar(destino, "100.00", clave, evidencia).codigo()).isEqualTo("AP-CU11-18");
        assertThat(ordenes()).isZero();
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }

    @Test
    @DisplayName(
            "segundo factor real en perfil local: sin evidencia AP-CU11-02; la de otro importe o inventada AP-CU11-07")
    void segundoFactorReal() {
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();
        assertThat(retirar(destino, "100.00", clave, null).codigo()).isEqualTo("AP-CU11-02");
        assertThat(retirar(destino, "900.00", clave, evidencia(destino, "100.00", clave))
                        .codigo())
                .isEqualTo("AP-CU11-07");
        assertThat(retirar(destino, "100.00", clave, "una-evidencia-inventada-cualquiera")
                        .codigo())
                .isEqualTo("AP-CU11-07");
        assertThat(ordenes()).isZero();
    }

    @Test
    @DisplayName("con un bloqueo de autoridad vigente no se retira: la persona no lo ve, el servicio si (AP-CU11-05)")
    void bloqueoDeAutoridad() {
        UUID autoridad = fixtura.usuario();
        transaccion.execute(t -> bloqueoCU.ejecutar(bloqueo(), operadorDe(autoridad)));
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();

        var r = retirar(destino, "100.00", clave, evidencia(destino, "100.00", clave));

        assertThat(r.codigo()).as(r.crudo()).isEqualTo("AP-CU11-05");
        assertThat(ordenes()).isZero();
    }

    private bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad.EntradaBloqueo bloqueo() {
        return new bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad.EntradaBloqueo(
                billetera,
                "JUZGADO",
                "INMOVILIZACION",
                "OF-" + UUID.randomUUID().toString().substring(0, 8),
                java.util.Optional.of(EscenarioDeRetiro.bob("50.00")),
                "PARCIAL",
                "https://oficios/x.pdf",
                "a".repeat(64));
    }

    @Test
    @DisplayName("autorizacion · nadie ve ni termina el retiro de otro (404); sin permiso, 403")
    void ajenos() {
        UUID orden = retiroPedido("100.00");
        UUID otra = fixtura.usuario();
        UUID billeteraDeOtra = fixtura.billetera(otra, "ESTANDAR", BigDecimal.ZERO);

        assertThat(pedir(otra, "/billetera/" + billetera + "/retiros").estado()).isEqualTo(404);
        assertThat(pedir(otra, "/billetera/" + billetera + "/retiros/" + orden).estado())
                .isEqualTo(404);
        assertThat(pedir(otra, "/billetera/" + billeteraDeOtra + "/retiros/" + orden)
                        .estado())
                .isEqualTo(404);
        assertThat(simular(otra, orden, "PAGADO").estado()).isEqualTo(404);
        assertThat(simular(persona, UUID.randomUUID(), "PAGADO").estado()).isEqualTo(404);
        assertThat(pedirComo(persona, "PARTICIPANTE", "/billetera/" + billetera + "/retiros", "OTRO_PERMISO")
                        .estado())
                .isEqualTo(403);
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");
    }

    @Test
    @DisplayName("mis retiros · tres en paginas de dos: sin repetir ni saltear; un cursor inventado, AP-CU11-20")
    void paginas() {
        UUID a = retiroPedido("10.00");
        UUID b = retiroPedido("20.00");
        UUID c = retiroPedido("30.00");
        String ruta = "/billetera/" + billetera + "/retiros?limite=2";
        var primera = pedir(persona, ruta).json();
        var segunda = pedir(
                        persona,
                        ruta + "&cursor=" + primera.path("proximoCursor").asText())
                .json();
        assertThat(primera.path("items").findValuesAsText("ordenRetiroId")).containsExactly(c.toString(), b.toString());
        assertThat(segunda.path("items").findValuesAsText("ordenRetiroId")).containsExactly(a.toString());
        assertThat(segunda.path("proximoCursor").isMissingNode()
                        || segunda.path("proximoCursor").isNull())
                .isTrue();
        assertThat(pedir(persona, ruta + "&cursor=inventado").codigo()).isEqualTo("AP-CU11-20");
    }

    @Test
    @DisplayName(
            "reversa · CU-14 devuelve el saldo, escribe el contra-asiento y la orden queda REVERSADA; el mayor en 0")
    void reversa() {
        UUID orden = retiroPedido("300.00");
        simular(persona, orden, "PAGADO");
        UUID transaccion = transaccionDe(orden);
        UUID pide = fixtura.usuario();
        UUID autoriza = fixtura.usuario();
        var solicitud = reversos.solicitar(
                new EntradaReverso(
                        "e1-" + orden,
                        transaccion,
                        "ERROR_OPERATIVO",
                        "El banco devolvio el pago: la cuenta de destino estaba cerrada."),
                operadorDe(pide));

        var reverso = reversos.autorizar(solicitud.solicitudId(), operadorDe(autoriza));

        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(pedir(persona, "/billetera/" + billetera + "/retiros/" + orden)
                        .json()
                        .path("estado")
                        .asText())
                .isEqualTo("REVERSADA");
        assertThat(asientoDe(reverso.transaccionReversoId()))
                .containsExactly("ACTIVO debe=300.00 haber=0.00 BOB", "PASIVO debe=0.00 haber=300.00 BOB");
        System.out.println("E1 CONTRA-ASIENTO retiro 300.00 " + asientoDe(reverso.transaccionReversoId()));
        var saldosDelMayor = dslFixtura.fetch(
                """
                SELECT m.cuenta_id, SUM(m.debe) - SUM(m.haber) AS saldo
                  FROM nucleo_financiero.movimiento_contable m
                  JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                 WHERE a.origen_id = ? GROUP BY m.cuenta_id
                """,
                transaccion);
        assertThat(saldosDelMayor).hasSize(2).allSatisfy(f -> assertThat(f.get("saldo", BigDecimal.class))
                .isEqualByComparingTo("0.00"));
        System.out.println("E1 CUADRE retiro+reversa por cuenta "
                + saldosDelMayor.map(f -> f.get("saldo").toString()));
    }
}
