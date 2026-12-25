package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.AvisarPeriodosSinCompletar;
import bo.aportaya.aportes.infraestructura.PeriodosSinCompletarRepositorio;
import bo.aportaya.aportes.infraestructura.RecaudoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 62: paso el dia de pago y al grupo le falta completar. Contra PostgreSQL real y el outbox. */
class PeriodosSinCompletarRepositorioTest extends BaseDePeriodoRecaudado {

    private static final String SIN_COMPLETAR = "aportes.periodo_sin_completar";
    private final LocalDate hoy = Reloj.delSistema().hoy();

    /** Antes que la limpieza de la base: la orden apunta a la cuota. */
    @AfterEach
    void sinOrdenes() {
        dslFixtura.execute("DELETE FROM aportes.orden_cobro WHERE referencia_unica LIKE 'sin-completar-%'");
    }

    private void correr() {
        var avisar = new AvisarPeriodosSinCompletar(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new PeriodosSinCompletarRepositorio(),
                new RecaudoRepositorio(),
                consumidos,
                new Outbox("aportes"),
                Reloj.delSistema(),
                500);
        avisar.correr(ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString())));
    }

    private Periodo vencidoEl(LocalDate dia, int cuotas) {
        var p = periodoCon(cuotas);
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET fecha_vencimiento = ?, fecha_fin_gracia = ? WHERE periodo_id = ?",
                dia,
                dia.plusDays(3),
                p.periodoId());
        return p;
    }

    private int avisados(Periodo p) {
        return eventos(SIN_COMPLETAR, p.periodoId());
    }

    @Test
    @DisplayName(
            "vencido sin completar: UN evento con exactamente los campos del pacto, aunque el trabajo corra dos veces")
    void unaVez() throws Exception {
        var p = vencidoEl(hoy.minusDays(1), 2);
        pagar(p.obligaciones().get(0), p.ctx(), "500.00");

        correr();
        correr();

        assertThat(avisados(p)).isEqualTo(1);
        var json = new ObjectMapper();
        var carga = json.readTree(dslFixtura
                .fetchOne(
                        "SELECT payload::text FROM aportes.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                        SIN_COMPLETAR,
                        p.periodoId())
                .get(0, String.class));
        var pacto = json.readTree(Files.readString(Path.of("")
                .toAbsolutePath()
                .resolve("../../contratos/pactos/aportes-entregas-periodo-sin-completar.json")
                .normalize()));
        assertThat(carga.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(() -> pacto.path("campos")
                .fieldNames());
        assertThat(carga.path("grupoId").asText()).isEqualTo(p.grupoId().toString());
    }

    @Test
    @DisplayName("limite: un periodo con datos rotos no deja sin aviso a los demas")
    void unoRotoNoFrenaAlResto() {
        var roto = vencidoEl(hoy.minusDays(5), 2);
        // Un periodo con cuotas de dos grupos: el recaudo no se puede calcular (AP-CU21-05).
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET grupo_id = ? WHERE id = ?",
                periodoCon(1).grupoId(),
                roto.obligaciones().get(1));
        var sano = vencidoEl(hoy.minusDays(1), 2);

        correr();

        assertThat(avisados(roto)).isZero();
        assertThat(avisados(sano)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: el dia del vencimiento todavia no, y un periodo completo nunca")
    void todaviaNoOYaEsta() {
        var venceHoy = vencidoEl(hoy, 2);
        var completo = vencidoEl(hoy.minusDays(1), 2);
        completo.obligaciones().forEach(o -> pagar(o, completo.ctx(), "500.00"));

        correr();

        assertThat(avisados(venceHoy)).isZero();
        assertThat(avisados(completo)).isZero();
    }

    @Test
    @DisplayName("limite: con un pago QR en camino espera; vencida esa orden, avisa en la corrida siguiente")
    void pagoEnCamino() {
        var p = vencidoEl(hoy.minusDays(1), 2);
        UUID orden = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO aportes.orden_cobro (id, obligacion_id, proveedor_id, monto_exacto, moneda, referencia_unica,
                    estado, emitida_en, expira_en, clave_idempotencia)
                VALUES (?, ?, ?, 500.00, 'BOB', ?, 'ESCANEADA', now(), now() + interval '10 minutes', ?)
                """,
                orden,
                p.obligaciones().get(1),
                fixtura.proveedor("QR-" + orden.toString().substring(0, 8), false, 1),
                "sin-completar-" + orden,
                "k-" + orden);

        correr();
        assertThat(avisados(p)).isZero();

        dslFixtura.execute(
                "UPDATE aportes.orden_cobro SET emitida_en = now() - interval '1 hour', expira_en = now() - interval '1 minute' WHERE id = ?",
                orden);
        correr();
        assertThat(avisados(p)).isEqualTo(1);
    }
}
