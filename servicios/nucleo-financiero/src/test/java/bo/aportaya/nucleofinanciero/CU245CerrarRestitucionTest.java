package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import bo.aportaya.nucleofinanciero.infraestructura.IndicadoresDelMayorRepositorio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Periodo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** CU-245 · recuperar, acordar o asumir lo que un reverso no pudo devolver, por HTTP y con el rol real de la base. */
@TestPropertySource(properties = "RESTITUCION_ASUMIR_PERDIDA_HABILITADO=true")
class CU245CerrarRestitucionTest extends BaseDeRestituciones {

    @Test
    @DisplayName(
            "Dado un reverso que no se pudo hacer por falta de saldo · Cuando una persona de Tesorería registra lo recuperado y otra lo autoriza · Entonces queda un asiento que cuadra, no falta nada y ninguna billetera se movió")
    void recuperada() {
        String saldo = saldos(billetera);
        int alarma = enLaAlarma();
        String acto = pedido(cobro("RECUPERADA", "100.00", "recibo 1-" + reverso));
        assertThat(asientosDe(acto)).as("pedir no asienta").isZero();
        assertThat(falta()).isEqualTo("100.00");
        assertThat(enLaAlarma()).as("pedido y sin autorizar sigue contando").isEqualTo(alarma);

        var r = autorizarActo(autoriza, acto);

        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        String asiento = r.json().path("asientoId").asText();
        assertThat(lineas(asiento)).containsExactly(COBRADA + "|100.00|0.00", POR_DEVOLVER + "|0.00|100.00");
        System.out.println("ASIENTO | restitucion recuperada -> " + lineas(asiento));
        var fila = laFila();
        assertThat(fila.path("falta").path("monto").asText()).isEqualTo("0.00");
        assertThat(fila.path("cerrada").asBoolean()).isTrue();
        assertThat(fila.path("actos").get(0).path("resueltoPor").asText()).isEqualTo(autoriza.toString());
        assertThat(enLaAlarma()).isEqualTo(alarma - 1);
        assertThat(saldos(billetera)).as("nunca del saldo de la persona").isEqualTo(saldo);
    }

    @Test
    @DisplayName(
            "Dado un acuerdo en dos pagos ya autorizado · Cuando se autoriza el primer pago · Entonces falta exactamente el resto y el acuerdo sigue al día")
    void acuerdoEnPagos() {
        LocalDate hoy = LocalDate.now(java.time.ZoneId.of("America/La_Paz"));
        int alarma = enLaAlarma();
        var acuerdo = hecho(acuerdo(hoy, hoy.plusMonths(1)));
        assertThat(acuerdo.hasNonNull("asientoId")).as("todavia no volvio nada").isFalse();
        assertThat(acuerdo.path("cuotas")).hasSize(2);
        assertThat(falta()).isEqualTo("100.00");
        assertThat(enLaAlarma()).as("va al dia").isEqualTo(alarma - 1);

        var pago = hecho(cobro("PAGO", "60.00", "deposito A-" + reverso));

        assertThat(lineas(pago.path("asientoId").asText()))
                .containsExactly(COBRADA + "|60.00|0.00", POR_DEVOLVER + "|0.00|60.00");
        assertThat(falta()).isEqualTo("40.00");
        assertThat(laFila().path("acuerdoAlDia").asBoolean()).isTrue();
        hecho(cobro("PAGO", "40.00", "deposito B-" + reverso));
        assertThat(laFila().path("cerrada").asBoolean()).isTrue();
    }

    @Test
    @DisplayName(
            "Dado un acuerdo cuyo primer pago no llegó · Cuando pasan sus días de tolerancia · Entonces vuelve a la alarma de Tesorería, y registrar el pago atrasado la saca")
    void acuerdoAtrasado() {
        LocalDate hoy = LocalDate.now(java.time.ZoneId.of("America/La_Paz"));
        int alarma = enLaAlarma();
        var acuerdo = hecho(acuerdo(hoy, hoy.plusMonths(1)));
        venceHace(acuerdo.path("id").asText(), 5);
        assertThat(enLaAlarma())
                .as("el ultimo dia de tolerancia todavia va al dia")
                .isEqualTo(alarma - 1);
        venceHace(acuerdo.path("id").asText(), 6);
        assertThat(enLaAlarma()).isEqualTo(alarma);
        assertThat(laFila().path("acuerdoAlDia").asBoolean()).isFalse();

        hecho(cobro("PAGO", "60.00", "deposito C-" + reverso));

        assertThat(enLaAlarma()).isEqualTo(alarma - 1);
    }

    private static void venceHace(String acuerdo, int dias) {
        sinDisparadores(
                """
                UPDATE nucleo_financiero.cuota_de_restitucion
                   SET vence_en = (now() AT TIME ZONE 'America/La_Paz')::date - ? WHERE acto_id = ?::uuid AND numero = 1""",
                dias,
                acuerdo);
    }

    @Test
    @DisplayName(
            "Dado un reverso al que le falta una parte · Cuando dos personas asumen lo que falta · Entonces esa parte queda como pérdida y la restitución se cierra")
    void asumida() {
        hecho(cobro("PAGO", "25.50", "deposito D-" + reverso));

        var acto = hecho(cuerpo("ASUMIDA", "74.50", "acta 7-" + reverso, ""));

        assertThat(lineas(acto.path("asientoId").asText()))
                .containsExactly(PERDIDA + "|74.50|0.00", POR_DEVOLVER + "|0.00|74.50");
        assertThat(laFila().path("cerrada").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("compensa · un cierre no se deshace: se corrige con su contra-asiento, y vuelve a faltar lo mismo")
    void correccion() {
        String constancia = "recibo 9-" + reverso;
        var cierre = hecho(cobro("RECUPERADA", "100.00", constancia));
        String corrige = ",\"corrigeId\":\"" + cierre.path("id").asText() + "\"";

        var correccion = hecho(cuerpo("CORRECCION", "100.00", "nota 1-" + reverso, corrige));

        assertThat(lineas(correccion.path("asientoId").asText()))
                .containsExactly(POR_DEVOLVER + "|100.00|0.00", COBRADA + "|0.00|100.00");
        assertThat(falta()).isEqualTo("100.00");
        assertThat(lineas(cierre.path("asientoId").asText()))
                .as("el original queda")
                .hasSize(2);
        var otraVez = pedirActo(pide, UUID.randomUUID(), cuerpo("CORRECCION", "100.00", "nota 2-" + reverso, corrige));
        assertThat(otraVez.codigo()).isEqualTo("AP-CU245-07");
        // Corregido, su constancia vuelve a servir.
        hecho(cobro("RECUPERADA", "100.00", constancia));
        assertThat(falta()).isEqualTo("0.00");
    }

    @Test
    @DisplayName("compensa · corregir un acuerdo no cambia lo que falta: no habia movido nada")
    void corregirUnAcuerdo() {
        LocalDate hoy = LocalDate.now(java.time.ZoneId.of("America/La_Paz"));
        var acuerdo = hecho(acuerdo(hoy, hoy.plusMonths(1)));

        var correccion = hecho(cuerpo(
                "CORRECCION",
                "100.00",
                "nota 3-" + reverso,
                ",\"corrigeId\":\"" + acuerdo.path("id").asText() + "\""));

        assertThat(correccion.hasNonNull("asientoId")).isFalse();
        assertThat(falta()).isEqualTo("100.00");
        assertThat(laFila().path("acuerdoAlDia").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("reintento · la misma clave devuelve el mismo pedido y autorizar dos veces deja un solo asiento")
    void reintento() {
        UUID clave = UUID.randomUUID();
        String cuerpo = cobro("RECUPERADA", "100.00", "recibo 2-" + reverso);
        String acto = pedirActo(pide, clave, cuerpo).json().path("id").asText();
        assertThat(pedirActo(pide, clave, cuerpo).json().path("id").asText()).isEqualTo(acto);
        assertThat(pedirActo(pide, clave, cobro("PAGO", "10.00", "otro-" + reverso))
                        .codigo())
                .isEqualTo("AP-CU245-07");

        assertThat(autorizarActo(autoriza, acto).estado()).isEqualTo(200);
        assertThat(autorizarActo(autoriza, acto).codigo()).isEqualTo("AP-CU245-02");
        assertThat(asientosDe(acto)).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia · seis pedidos a la vez dejan uno, y seis autorizaciones a la vez un solo asiento")
    void aLaVez() throws Exception {
        try (var hilos = Executors.newFixedThreadPool(6)) {
            var pedidos = hilos.invokeAll(java.util.stream.IntStream.range(0, 6)
                    .<Callable<Http>>mapToObj(i -> () -> pedirActo(
                            pide, UUID.randomUUID(), cobro("RECUPERADA", "100.00", "recibo " + i + "-" + reverso)))
                    .toList());
            String acto = null;
            for (var p : pedidos) {
                if (p.get().estado() == 201) {
                    assertThat(acto).as("uno solo").isNull();
                    acto = p.get().json().path("id").asText();
                } else {
                    assertThat(p.get().codigo()).as(p.get().crudo()).isEqualTo("AP-CU245-02");
                }
            }
            String unico = acto;
            var respuestas = hilos.invokeAll(
                    java.util.Collections.<Callable<Http>>nCopies(6, () -> autorizarActo(autoriza, unico)));
            int hechas = 0;
            for (var r : respuestas) {
                hechas += r.get().estado() == 200 ? 1 : 0;
            }
            assertThat(hechas).isEqualTo(1);
            assertThat(asientosDe(unico)).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("cuadre · el listado filtra cerradas y pendientes, pagina sin repetir y deja rastro de quien miro")
    void listado() {
        hecho(cobro("RECUPERADA", "100.00", "recibo 3-" + reverso));
        UUID cerrada = reverso;
        UUID abierta =
                reverso(movimiento("RECARGA", "ORDEN_RECARGA", UUID.randomUUID(), "30.00", "BOB", null), "30.00");

        assertThat(ids("?cerradas=true&limite=100"))
                .contains(cerrada.toString())
                .doesNotContain(abierta.toString());
        assertThat(ids("?cerradas=false&limite=100"))
                .contains(abierta.toString())
                .doesNotContain(cerrada.toString());
        var primera = libro("restituciones?limite=1").json();
        var segunda = libro("restituciones?limite=1&despuesDe="
                        + primera.path("proximoDespuesDe").asText() + "&despuesDeId="
                        + primera.path("proximoDespuesDeId").asText())
                .json();
        assertThat(segunda.path("items").get(0).path("reversoId").asText())
                .isNotEqualTo(primera.path("items").get(0).path("reversoId").asText());
        assertThat(contar(
                        "SELECT count(*)::int FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?",
                        operador))
                .isPositive();
        assertThat(libro("restituciones?despuesDeId=" + cerrada).codigo()).isEqualTo("AP-CU245-07");
        assertThat(pedirComo(persona, "PARTICIPANTE", get("/contabilidad/restituciones"), "BILLETERA_VER")
                        .estado())
                .isEqualTo(403);
    }

    @Test
    @DisplayName(
            "cuadre · lo recuperado sale de lo cargado, y lo asumido no; el listado de reversos deja de decir pendiente")
    void loQueSeInforma() {
        // La recarga del caso con su asiento: el indicador sale del mayor. Su dia no cambia nunca; lo que vuelve resta
        // el dia en que se asienta.
        UUID asiento = asiento("BILLETERA", original, null, "", debe("100.00", "BOB"), haber("100.00", "BOB"));
        assertThat(asiento).isNotNull();
        LocalDate dia = LocalDate.parse(DIA);
        LocalDate hoy = LocalDate.now(ZoneId.of("America/La_Paz"));
        assertThat(cargado(dia)).isEqualByComparingTo("100.00");
        BigDecimal antes = cargado(hoy);
        assertThat(estadoDelReverso()).isEqualTo("PENDIENTE_DE_RESTITUCION");

        var pago = hecho(cobro("PAGO", "30.00", "deposito E-" + reverso));
        assertThat(cargado(hoy).subtract(antes)).isEqualByComparingTo("-30.00");
        hecho(cuerpo(
                "CORRECCION",
                "30.00",
                "nota 4-" + reverso,
                ",\"corrigeId\":\"" + pago.path("id").asText() + "\""));
        assertThat(cargado(hoy).subtract(antes))
                .as("corregido, vuelve a contar")
                .isEqualByComparingTo("0.00");
        hecho(cobro("PAGO", "40.00", "deposito F-" + reverso));
        hecho(cuerpo("ASUMIDA", "60.00", "acta 8-" + reverso, ""));

        assertThat(cargado(hoy).subtract(antes)).as("la perdida no volvio").isEqualByComparingTo("-40.00");
        assertThat(cargado(dia)).as("lo ya publicado no cambia").isEqualByComparingTo("100.00");
        assertThat(estadoDelReverso()).isEqualTo("RESTITUCION_CERRADA");
    }

    private static BigDecimal cargado(LocalDate dia) {
        return new IndicadoresDelMayorRepositorio()
                .porTipoDeTransaccion(dslFixtura, "RECARGA", new Periodo(dia, dia), Moneda.BOB)
                .total()
                .monto();
    }

    private String estadoDelReverso() {
        var r = pedirComo(
                operador, "BACKOFFICE", get("/contabilidad/reversos").param("limite", "100"), "AUDITORIA_LEER");
        for (var f : r.json().path("items")) {
            if (f.path("reversoId").asText().equals(reverso.toString())) {
                return f.path("estado").asText();
            }
        }
        throw new AssertionError(r.crudo());
    }

    private List<String> ids(String consulta) {
        var salida = new java.util.ArrayList<String>();
        libro("restituciones" + consulta)
                .json()
                .path("items")
                .forEach(i -> salida.add(i.path("reversoId").asText()));
        return salida;
    }
}
