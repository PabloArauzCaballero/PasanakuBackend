package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CoberturaYRecargoAlVencerLaGracia;
import bo.aportaya.garantia.aplicacion.CoberturaYRecargoAlVencerLaGracia.Resultado;
import bo.aportaya.garantia.aplicacion.RecargoPorMoraAutomatico;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S1.M9 · el disparo del modelo A: el aviso de una cuota en mora cubre la cuota con el fondo del grupo y aplica el
 * recargo, sin humano y una sola vez. Contra PostgreSQL real; parametros del modelo A SINTETICOS (tasa 1.25 %, tope 10 %
 * de la cuota). Tres niveles: correcto, limite (gracia que vence hoy, saldo igual a la cuota, aviso sin
 * {@code finDeGracia}, reproceso) e invalido (sin fondo, sin saldo, sin expediente, moneda distinta).
 */
class CUCoberturaYRecargoAlVencerLaGraciaTest extends BaseDeCobertura {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private CoberturaYRecargoAlVencerLaGracia disparo() {
        return new CoberturaYRecargoAlVencerLaGracia(
                new Datos(dsl),
                new FondoRepositorio(),
                new ExpedienteRepositorio(),
                servicio(),
                new RecargoPorMoraAutomatico(
                        new Datos(dsl),
                        new DeudaRepositorio(),
                        new Outbox("garantia"),
                        ParametrosSinteticos.parametros(),
                        Reloj.delSistema()),
                Reloj.delSistema());
    }

    private CuotaEnMora aviso(Caso c, String monto, int diasMora, LocalDate finDeGracia) {
        return new CuotaEnMora(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.obligacion(),
                c.grupo(),
                c.periodo(),
                UUID.randomUUID(),
                c.participante(),
                Dinero.de(monto, Moneda.BOB),
                diasMora,
                finDeGracia);
    }

    private Resultado aplicar(CuotaEnMora e, UUID usuario) {
        return transaccion.execute(t -> disparo().aplicar(e, usuario));
    }

    private BigDecimal deuda(Caso c, String columna) {
        return (BigDecimal) dsl.fetchOne(
                        "SELECT %s FROM garantia.deuda_participante WHERE registro_id = ?".formatted(columna),
                        c.registro())
                .get(0);
    }

    @Test
    @DisplayName(
            "correcto · vence la gracia: el fondo cubre 500 (1000 → 500), la deuda con el fondo nace en 500.00 y el recargo"
                    + " (1.25 % = 6.25) se suma a ella; los dos asientos salen en eventos del outbox")
    void correcto() {
        var c = caso("1000.00");
        LocalDate ayer = Reloj.delSistema().hoy().minusDays(1);

        assertThat(aplicar(aviso(c, "500.00", 1, ayer), c.usuario())).isEqualTo(Resultado.COBERTURA_Y_RECARGO);

        assertThat(saldo(c)).isEqualByComparingTo("500.00");
        assertThat(movimientos(c)).isEqualTo(1);
        assertThat(deuda(c, "saldo_actual")).isEqualByComparingTo("506.25");
        assertThat(deuda(c, "recargos_acumulados")).isEqualByComparingTo("6.25");
        assertThat(
                        contar(
                                """
                        SELECT count(*) FROM garantia.evento_dominio WHERE tipo = 'garantia.recargo_aplicado'
                           AND payload->>'monto' = '6.25' AND payload->>'moneda' = 'BOB'"""))
                .isEqualTo(1);
        // Asientos propuestos (garantia propone, el mayor registra): se imprimen para la evidencia de la regla 91.6.
        for (String tipo : new String[] {"garantia.cobertura_aplicada", "garantia.recargo_aplicado"}) {
            System.out.println("ASIENTO PROPUESTO | " + tipo + " | "
                    + dsl.fetchOne(
                                    "SELECT payload::text FROM garantia.evento_dominio WHERE tipo = ? ORDER BY ocurrido_en DESC LIMIT 1",
                                    tipo)
                            .get(0));
        }
        // Cuadre: lo que sale del fondo (500) es lo que debe el moroso al fondo en capital; el recargo NO es del fondo.
        assertThat(deuda(c, "saldo_actual").subtract(deuda(c, "recargos_acumulados")))
                .isEqualByComparingTo(new BigDecimal("1000.00").subtract(saldo(c)));
    }

    @Test
    @DisplayName(
            "limite · reproceso del mismo aviso (y de otro con distinto id): un solo movimiento, una sola cobertura, una"
                    + " sola deuda y el recargo UNA vez")
    void reprocesoIdempotente() {
        var c = caso("1000.00");
        LocalDate ayer = Reloj.delSistema().hoy().minusDays(1);

        aplicar(aviso(c, "500.00", 1, ayer), c.usuario());
        assertThat(aplicar(aviso(c, "500.00", 1, ayer), c.usuario())).isEqualTo(Resultado.COBERTURA_Y_RECARGO);

        assertThat(movimientos(c)).isEqualTo(1);
        assertThat(saldo(c)).isEqualByComparingTo("500.00");
        assertThat(contar("SELECT count(*) FROM garantia.deuda_participante WHERE registro_id = ?", c.registro()))
                .isEqualTo(1);
        assertThat(deuda(c, "recargos_acumulados")).isEqualByComparingTo("6.25");
        assertThat(contar("SELECT count(*) FROM garantia.evento_dominio WHERE tipo = 'garantia.recargo_aplicado'"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "limite · la gracia que vence HOY todavia no cubre ni recarga; un aviso sin finDeGracia (productor anterior) la"
                    + " deriva de diasMora; saldo igual a la cuota deja el fondo en cero")
    void bordes() {
        var c = caso("500.00");
        LocalDate hoy = Reloj.delSistema().hoy();

        assertThat(aplicar(aviso(c, "500.00", 1, hoy), c.usuario())).isEqualTo(Resultado.GRACIA_NO_VENCIDA);
        assertThat(movimientos(c)).isZero();
        assertThat(contar("SELECT count(*) FROM garantia.deuda_participante WHERE registro_id = ?", c.registro()))
                .isZero();

        // Sin finDeGracia en el aviso: con 1 dia de mora el ultimo dia de gracia fue ayer.
        assertThat(aplicar(aviso(c, "500.00", 1, null), c.usuario())).isEqualTo(Resultado.COBERTURA_Y_RECARGO);
        assertThat(saldo(c)).isEqualByComparingTo("0.00");
        assertThat(deuda(c, "saldo_actual")).isEqualByComparingTo("506.25");
    }

    @Test
    @DisplayName("invalido · un grupo SIN fondo no cubre ni recarga ni falla: SIN_FONDO y el expediente sigue su curso")
    void sinFondo() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        var registro = declarar(usuario, e);
        var c = new Caso(usuario, e.participanteId(), e.grupoId(), e.periodoId(), e.obligacionId(), registro, null);

        assertThat(aplicar(aviso(c, "500.00", 1, Reloj.delSistema().hoy().minusDays(1)), usuario))
                .isEqualTo(Resultado.SIN_FONDO);

        assertThat(contar("SELECT count(*) FROM garantia.deuda_participante WHERE registro_id = ?", registro))
                .isZero();
        assertThat(contar(
                        "SELECT count(*) FROM garantia.cobertura_incumplimiento WHERE obligacion_id = ?",
                        c.obligacion()))
                .isZero();
    }

    @Test
    @DisplayName(
            "invalido · el fondo sin saldo suficiente NO cubre ni recarga (no se inventa una deuda): SIN_SALDO, cobertura"
                    + " RECHAZADA con su motivo y el fondo intacto")
    void sinSaldo() {
        var c = caso("100.00");

        assertThat(aplicar(aviso(c, "500.00", 1, Reloj.delSistema().hoy().minusDays(1)), c.usuario()))
                .isEqualTo(Resultado.SIN_SALDO);

        assertThat(saldo(c)).isEqualByComparingTo("100.00");
        assertThat(contar("SELECT count(*) FROM garantia.deuda_participante WHERE registro_id = ?", c.registro()))
                .isZero();
        assertThat(contar(
                        "SELECT count(*) FROM garantia.cobertura_incumplimiento WHERE obligacion_id = ? AND estado = 'RECHAZADA'",
                        c.obligacion()))
                .isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM garantia.evento_dominio WHERE tipo = 'garantia.recargo_aplicado'"))
                .isZero();
    }

    @Test
    @DisplayName(
            "invalido · sin expediente para la obligacion no hay a que colgar la deuda: SIN_EXPEDIENTE, nada se escribe")
    void sinExpediente() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        UUID fondo = fixtura.fondo(e.grupoId(), "1000.00");
        var c = new Caso(
                usuario, e.participanteId(), e.grupoId(), e.periodoId(), e.obligacionId(), UUID.randomUUID(), fondo);

        assertThat(aplicar(aviso(c, "500.00", 1, Reloj.delSistema().hoy().minusDays(1)), usuario))
                .isEqualTo(Resultado.SIN_EXPEDIENTE);

        assertThat(saldo(c)).isEqualByComparingTo("1000.00");
    }

    @Test
    @DisplayName("invalido · una cuota en otra moneda que la del fondo se rechaza sin tipo de cambio (regla 91.1.2)")
    void otraMoneda() {
        var c = caso("1000.00");
        var enDolares = new CuotaEnMora(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.obligacion(),
                c.grupo(),
                c.periodo(),
                UUID.randomUUID(),
                c.participante(),
                Dinero.de("500.00", Moneda.USD),
                1,
                Reloj.delSistema().hoy().minusDays(1));

        assertThatThrownBy(() -> aplicar(enDolares, c.usuario())).isInstanceOf(ErrorDeDominio.class);

        assertThat(saldo(c)).isEqualByComparingTo("1000.00");
        assertThat(movimientos(c)).isZero();
    }

    private UUID declarar(UUID usuario, FixturaDeGarantia.Escenario e) {
        return transaccion
                .execute(t -> expedienteCU.declarar(
                        new EntradaDeclaracion(
                                "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                                usuario,
                                e.participanteId(),
                                e.grupoId(),
                                e.periodoId(),
                                e.cupoId(),
                                e.obligacionId(),
                                "APORTE_IMPAGO",
                                "GRAVE",
                                "AUTOMATICO_VENCIMIENTO",
                                Dinero.de("500.00", Moneda.BOB),
                                30,
                                true,
                                "LOG_SISTEMA",
                                "Vencido y sin pago",
                                null,
                                null),
                        contextoDe(fixtura.usuario())))
                .expedienteId();
    }
}
