package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.aplicacion.IndicadoresDeMora;
import bo.aportaya.aportes.infraestructura.IndicadoresDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.PersonasDeAportesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · H4.S1.M3 — tasa de mora, dinero en mora y lo cobrado tarde. Se mide el DELTA de cada prueba. */
class CUIndicadoresDeMoraTest extends BaseDeAportes {

    private final IndicadoresDeAportesRepositorio repositorio = new IndicadoresDeAportesRepositorio();
    private final PersonasDeAportesRepositorio personas = new PersonasDeAportesRepositorio();

    @AfterEach
    void limpiar() {
        dslFixtura.execute("DELETE FROM aportes.orden_cobro WHERE referencia_unica LIKE 'personas-%'");
        fixtura.limpiar();
    }

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private <T> T leer(java.util.function.Function<org.jooq.DSLContext, T> consulta) {
        return transaccion.execute(t -> new Datos(dsl).conContexto(sistema(), consulta));
    }

    private LocalDate finDeGracia(UUID obligacion) {
        return dslFixtura
                .fetchOne("SELECT fecha_fin_gracia FROM aportes.obligacion_aporte WHERE id = ?", obligacion)
                .get(0, LocalDate.class);
    }

    private UUID pagarTarde(UUID obligacion, UUID usuario) {
        transaccion.execute(t -> cobroCU.acreditar(
                new EntradaCobro(
                        "tarde-" + obligacion,
                        obligacion,
                        Dinero.de("500.00", Moneda.BOB),
                        Dinero.de("0.00", Moneda.BOB),
                        "BILLETERA_MOVIL",
                        "ref-tarde",
                        Optional.empty(),
                        true),
                contextoDe(usuario)));
        return dsl.fetchOne("SELECT id FROM aportes.pago WHERE obligacion_id = ?", obligacion)
                .get(0, UUID.class);
    }

    private static LocalDate hoy() {
        return LocalDate.now(ZoneId.of("America/La_Paz"));
    }

    @Test
    @DisplayName("cuadre: una obligación de Bs 500 vencida y sin pagar suma 500 al dinero en mora y un caso a la tasa")
    void vencidaSinPagar() {
        var moraAntes = leer(d -> repositorio.dineroEnMora(d, hoy().plusDays(1), "BOB"));
        var o = fixtura.obligacion(fixtura.usuario(), "500.00", -10);
        LocalDate gracia = finDeGracia(o.id());

        var moraDespues = leer(d -> repositorio.dineroEnMora(d, hoy().plusDays(1), "BOB"));
        var tasa = leer(d -> repositorio.mora(d, gracia, gracia));

        assertThat(moraDespues.total().subtract(moraAntes.total())).isEqualByComparingTo("500.00");
        assertThat(tasa.enMora()).isPositive();
        assertThat(tasa.exigibles()).isGreaterThanOrEqualTo(tasa.enMora());
    }

    @Test
    @DisplayName(
            "cuadre: pagar hoy una obligación vencida suma a lo cobrado tarde y la saca del dinero en mora; reversarlo lo quita")
    void pagoTarde() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        var tardeAntes = leer(d -> repositorio.cobradoTarde(d, hoy().minusDays(1), hoy().plusDays(1), "BOB"));
        var moraAntes = leer(d -> repositorio.dineroEnMora(d, hoy().plusDays(1), "BOB"));

        pagarTarde(o.id(), usuario);

        var tardeDespues = leer(d -> repositorio.cobradoTarde(d, hoy().minusDays(1), hoy().plusDays(1), "BOB"));
        var moraDespues = leer(d -> repositorio.dineroEnMora(d, hoy().plusDays(1), "BOB"));
        assertThat(tardeDespues.total().subtract(tardeAntes.total())).isEqualByComparingTo("500.00");
        assertThat(moraAntes.total().subtract(moraDespues.total())).isEqualByComparingTo("500.00");

        dsl.execute(
                """
                INSERT INTO aportes.historial_estado_pago (pago_id, estado_anterior, estado_nuevo, motivo, fecha_hora)
                SELECT id, 'ACREDITADO', 'REVERSADO', 'prueba de tablero', now() + interval '1 second'
                  FROM aportes.pago WHERE obligacion_id = ?
                """,
                o.id());
        assertThat(leer(d -> repositorio.cobradoTarde(d, hoy().minusDays(1), hoy().plusDays(1), "BOB"))
                        .total())
                .isEqualByComparingTo(tardeAntes.total());
        var calculado = leer(d -> new IndicadoresDeMora(repositorio, personas, Reloj.delSistema())
                        .calcular(d, PeriodoDeTablero.dia(hoy())))
                .get(2);
        assertThat(calculado.indicador().codigo()).isEqualTo("PENDIENTES_COBRADOS_PROPIO");
        assertThat(calculado.reconstruible()).as("corrige lo ya publicado").isTrue();
    }

    @Test
    @DisplayName("límite: un período viejo no publica dinero en mora (SIN_HISTORIA) y uno vacío no tiene valores")
    void sinHistoria() {
        var calculador = new IndicadoresDeMora(repositorio, personas, Reloj.delSistema());

        var viejo = leer(d -> calculador.calcular(d, PeriodoDeTablero.de("2001-01")));

        assertThat(viejo)
                .extracting(c -> c.indicador().codigo())
                .containsExactly(
                        "TASA_MORA", "DINERO_EN_MORA", "PENDIENTES_COBRADOS_PROPIO", "PENDIENTES_COBRADOS_PROPIO");
        assertThat(viejo).allSatisfy(c -> assertThat(c.indicador().valor()).isNull());
        assertThat(viejo.get(1).indicador().motivo())
                .isEqualTo(bo.aportaya.plataforma.dominio.Indicador.Motivo.SIN_HISTORIA);
    }

    @Test
    @DisplayName("rechaza contar en mora una obligación que todavía no venció")
    void noVencida() {
        var antes = leer(d -> repositorio.dineroEnMora(d, hoy().plusDays(1), "BOB"));

        fixtura.obligacion(fixtura.usuario(), "500.00", 10);

        assertThat(leer(d -> repositorio.dineroEnMora(d, hoy().plusDays(1), "BOB"))
                        .total())
                .isEqualByComparingTo(antes.total());
    }

    private void ordenDe(UUID obligacion, UUID pagador, UUID proveedor) {
        dsl.execute(
                """
                INSERT INTO aportes.orden_cobro (id, obligacion_id, proveedor_id, monto_exacto, moneda, referencia_unica,
                    estado, emitida_en, expira_en, clave_idempotencia, usuario_pagador_id)
                VALUES (gen_random_uuid(), ?, ?, 500.00, 'BOB', ?, 'GENERADA', now(), now() + interval '1 hour', ?, ?)
                """,
                obligacion,
                proveedor,
                "personas-" + obligacion,
                "clave-" + obligacion,
                pagador);
    }

    @Test
    @DisplayName("privacidad: la misma persona en dos grupos es una; quien nunca emitió una orden no se cuenta")
    void personas() {
        UUID persona = fixtura.usuario();
        UUID proveedor = fixtura.proveedor("QR_PERSONAS", false, 1);
        var una = fixtura.obligacion(persona, "500.00", -10);
        var otra = fixtura.obligacion(persona, "500.00", -10);
        fixtura.obligacion(fixtura.usuario(), "500.00", -10);
        var gracia = finDeGracia(una.id());
        var entro = gracia;
        long antes = leer(d -> personas.delDineroEnMora(d, entro, entro, "BOB")).total();

        ordenDe(una.id(), persona, proveedor);
        ordenDe(otra.id(), persona, proveedor);

        PersonasDetras alEntrar = leer(d -> personas.delDineroEnMora(d, entro, entro, "BOB"));
        assertThat(alEntrar.total() - antes).isEqualTo(1);
        assertThat(alEntrar.esSaldo()).isTrue();
        // Todas las que tenian que pagar ese dia estan en mora: la tasa no puede decir que son todas.
        assertThat(leer(d -> personas.deLaTasaDeMora(d, gracia, gracia)).total())
                .isZero();
        // Deben, pero ese dia no entro nadie.
        var viejo = java.time.LocalDate.parse("2001-01-01");
        assertThat(leer(d -> personas.delDineroEnMora(d, viejo, viejo, "BOB")).total())
                .isZero();
    }

    @Test
    @DisplayName("privacidad: con el período de ayer, los tres indicadores dicen cuántas personas hay detrás")
    void todosCuentanPersonas() {
        var ayer = PeriodoDeTablero.dia(hoy().minusDays(1));
        var c = leer(d -> new IndicadoresDeMora(repositorio, personas, Reloj.delSistema()).calcular(d, ayer));

        assertThat(c).filteredOn(x -> x.indicador().valor() != null).allSatisfy(x -> assertThat(x.personas())
                .isNotNull());
        assertThat(c.get(2).personas()).isNotNull();
    }

    @Test
    @DisplayName("reverso tardío: lo cobrado queda en su día, resta en el que se reversó, y ahí la persona no cuenta")
    void reversoEnOtroPeriodo() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        ordenDe(o.id(), usuario, fixtura.proveedor("QR_REVERSO", false, 1));
        LocalDate despues = hoy().plusDays(40);
        long personasAntes =
                leer(d -> personas.quePagaronTarde(d, hoy(), hoy(), "BOB")).total();
        dsl.execute(
                """
                INSERT INTO aportes.historial_estado_pago (pago_id, estado_anterior, estado_nuevo, motivo, fecha_hora)
                VALUES (?, 'ACREDITADO', 'REVERSADO', 'prueba de tablero', CAST(? AS date) + interval '12 hours')
                """,
                pagarTarde(o.id(), usuario),
                despues);

        assertThat(leer(d -> personas.quePagaronTarde(d, hoy(), hoy(), "BOB")).total() - personasAntes)
                .isEqualTo(1);
        assertThat(leer(d -> repositorio.cobradoTarde(d, despues, despues, "BOB"))
                        .total())
                .isEqualByComparingTo("-500.00");
        assertThat(leer(d -> personas.quePagaronTarde(d, despues, despues, "BOB"))
                        .total())
                .isZero();
        assertThat(leer(d -> personas.quePagaronTarde(d, hoy(), despues, "BOB")).total() - personasAntes)
                .as("dentro del mismo período se deshizo")
                .isZero();
    }

    @Test
    @DisplayName(
            "fin de mes: lo que vence el último día entra en el saldo de ese mes, y no protege al que entra después")
    void venceElUltimoDia() {
        // Dos meses propios y viejos: antes de ellos no debe nadie mas en esta prueba.
        LocalDate enero = LocalDate.parse("2003-01-31");
        LocalDate febrero = LocalDate.parse("2003-02-28");
        UUID proveedor = fixtura.proveedor("QR_FIN_DE_MES", false, 1);
        for (LocalDate gracia : new LocalDate[] {enero, enero, enero, enero, enero.plusDays(12)}) {
            UUID persona = fixtura.usuario();
            var o = fixtura.obligacion(persona, "500.00", -10);
            ordenDe(o.id(), persona, proveedor);
            dsl.execute(
                    "UPDATE aportes.obligacion_aporte SET fecha_vencimiento = ?, fecha_fin_gracia = ? WHERE id = ?",
                    gracia,
                    gracia,
                    o.id());
        }

        var alCierreDeEnero = alCierre("2003-01", enero);
        var alCierreDeFebrero = alCierre("2003-02", febrero);

        assertThat(alCierreDeEnero.indicador().valor()).isEqualByComparingTo("2000.00");
        assertThat(alCierreDeEnero.personas().total()).isEqualTo(4);
        assertThat(alCierreDeEnero.personas().margen())
                .as("cuatro que deben lo mismo")
                .isEqualByComparingTo("200");
        assertThat(alCierreDeFebrero.indicador().valor()).isEqualByComparingTo("2500.00");
        assertThat(alCierreDeFebrero.personas().total())
                .as("de febrero es una sola: con las cuatro de enero pasaría el mínimo")
                .isEqualTo(1);
        assertThat(alCierreDeFebrero.personas().margen()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("la gracia de una cuota no se mueve: si alguien agrega una reprogramación, contar quién entró cambia")
    void nadieMueveLaGracia() throws java.io.IOException {
        // delDineroEnMora cuenta como nueva la deuda cuya gracia vencio en el mes. Si una ya vencida pasa a otro mes,
        // contaria dos
        // veces: quien lo agregue tiene que contar «no estaba en el cierre anterior» y recien entonces cambiar esta
        // prueba.
        var cambia =
                java.util.regex.Pattern.compile("(?is)update\\s+aportes\\.obligacion_aporte[^;]*fecha_fin_gracia\\s*="
                        + "|\\.update\\([^;]*obligacion_aporte[^;]*\\.set\\(DSL\\.field\\(\"fecha_fin_gracia");
        assertThat(cambia.matcher("UPDATE aportes.obligacion_aporte SET fecha_fin_gracia = ?")
                        .find())
                .isTrue();
        try (var fuentes = java.nio.file.Files.walk(java.nio.file.Path.of("src/main/java"))) {
            assertThat(fuentes.filter(f -> f.toString().endsWith(".java")).filter(f -> {
                        try {
                            return cambia.matcher(java.nio.file.Files.readString(f))
                                    .find();
                        } catch (java.io.IOException ilegible) {
                            throw new java.io.UncheckedIOException(ilegible);
                        }
                    }))
                    .isEmpty();
        }
    }

    /** El dinero en mora de ese mes, calculado la madrugada siguiente. */
    private bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado alCierre(String mes, LocalDate cierre) {
        var reloj = Reloj.fijo(cierre.plusDays(1)
                .atTime(2, 15)
                .atZone(ZoneId.of("America/La_Paz"))
                .toInstant());
        return leer(d -> new IndicadoresDeMora(repositorio, personas, reloj).calcular(d, PeriodoDeTablero.de(mes)))
                .get(1);
    }
}
