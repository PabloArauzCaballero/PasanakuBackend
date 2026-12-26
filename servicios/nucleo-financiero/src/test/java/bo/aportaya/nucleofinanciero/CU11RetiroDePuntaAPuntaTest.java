package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.DespacharRetiros;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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
                post("/pagos-de-prueba/retiros/" + orden + "/desembolso"),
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
    @DisplayName("rls · el servicio se conecta con el rol real, que no es dueño ni saltea la política de fila")
    void conElRolReal() {
        var rol = delServicio.fetchOne(
                "SELECT current_user::text, rolsuper, rolbypassrls FROM pg_roles WHERE rolname = current_user");
        assertThat(rol.get(0)).isEqualTo("svc_nucleo_financiero");
        assertThat(rol.get(1)).isEqualTo(false);
        assertThat(rol.get(2)).isEqualTo(false);
    }

    @Test
    @DisplayName(
            "Dado un retiro hacia la cuenta de cobro propia, verificada y pasado su enfriamiento · Cuando el planificador lo despacha y el proveedor confirma el pago · Entonces la orden queda PAGADA con su asiento: debe el saldo de la persona y haber la custodia · Y repetir el despacho o la confirmación no paga ni asienta dos veces")
    void hastaPagada() {
        UUID orden = retiroPedido("300.00");
        assertThat(saldos(billetera)).isEqualTo("700.00/300.00");

        assertThat(despacho.correr(sistema()).enProceso()).isEqualTo(1);
        assertThat(despacho.correr(sistema()).enProceso()).isEqualTo(1);
        var enCamino = pedir(persona, get("/billetera/" + billetera + "/retiros/" + orden))
                .json();
        assertThat(enCamino.path("estado").asText()).isEqualTo("EN_PROCESO");
        assertThat(enCamino.has("resueltoEn") && !enCamino.path("resueltoEn").isNull())
                .isFalse();

        var pagada = simular(persona, orden, "PAGADO");
        assertThat(pagada.estado()).as(pagada.crudo()).isEqualTo(200);
        assertThat(pagada.json().path("estado").asText()).isEqualTo("PAGADA");
        assertThat(pagada.json().path("destino").path("enmascarado").asText()).isEqualTo("****4321");
        assertThat(saldos(billetera)).isEqualTo("700.00/0.00");

        UUID transaccion = transaccionDe(orden);
        Asentado.exigir(dslFixtura, transaccion);
        CU51HoraDeLaRetencionTest.mismaHora(
                dslFixtura,
                dslFixtura
                        .fetchOne("SELECT retencion_id FROM nucleo_financiero.orden_retiro WHERE id = ?", orden)
                        .get(0, UUID.class),
                transaccion);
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
    @DisplayName("compensa · el proveedor rechaza: el saldo vuelve entero y no queda ni movimiento ni asiento")
    void rechazada() {
        UUID orden = retiroPedido("1000.00");
        assertThat(saldos(billetera)).isEqualTo("0.00/1000.00");

        var fin = simular(persona, orden, "RECHAZADO");

        assertThat(fin.json().path("estado").asText()).as(fin.crudo()).isEqualTo("RECHAZADA");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(transaccionDe(orden)).isNull();
    }

    @Test
    @DisplayName(
            "reintento · la misma clave devuelve la misma orden aunque la cuenta de cobro ya no se pueda consultar")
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

    @Test
    @DisplayName("rechaza · ver o terminar el retiro de otro (404); sin permiso, 403")
    void ajenos() {
        UUID orden = retiroPedido("100.00");
        UUID otra = fixtura.usuario();
        UUID billeteraDeOtra = fixtura.billetera(otra, "ESTANDAR", BigDecimal.ZERO);

        assertThat(pedir(otra, get("/billetera/" + billetera + "/retiros")).estado())
                .isEqualTo(404);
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
    @DisplayName(
            "Dada una persona con tres retiros · Cuando los lista de a dos · Entonces los ve del más nuevo al más viejo, sin repetir ni saltear · Y un cursor inventado se rechaza con AP-CU11-20")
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
            "Dado un retiro PAGADA que el banco devolvió · Cuando dos operadores lo reversan · Entonces el saldo vuelve, la orden queda REVERSADA y nace el contra-asiento · Y las dos cuentas del mayor quedan en cero")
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
                reversos.porComprobar(transaccion, operadorDe(persona)),
                operadorDe(pide));

        var reverso = reversos.autorizar(
                solicitud.solicitudId(), reversos.porComprobar(transaccion, operadorDe(persona)), operadorDe(autoriza));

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
