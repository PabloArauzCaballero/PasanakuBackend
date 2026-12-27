package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU19RechazarReembolso;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.RechazoDeReembolsoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** CU-19 · rechazar o retirar un reembolso pedido (condicion 160, R-BIL-56), con {@code svc_aportes}. */
class CU19RechazoTest extends BaseDeAportes {

    private static final String MOTIVO = "El pago estaba bien hecho: no corresponde devolverlo.";

    private final CU19RechazarReembolso rechazo = new CU19RechazarReembolso(
            new Datos(dsl),
            new PagoRepositorio(),
            new ObligacionRepositorio(),
            new RechazoDeReembolsoRepositorio(),
            new AuditoriaRepositorio(),
            Reloj.delSistema(),
            interesCU,
            transaccion.getTransactionManager());

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private static ContextoSesion responsable(UUID quien) {
        return ContextoSesion.de(
                quien, "RESPONSABLE_RIESGOS", new Traza(UUID.randomUUID().toString()));
    }

    private <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return acto.get();
        });
    }

    private UUID pagoDe(UUID usuario) {
        var obligacion = fixtura.obligacion(usuario, "100.00", 10);
        return transaccion
                .execute(t -> cobroCU.acreditar(
                        new EntradaCobro(
                                "cob-" + UUID.randomUUID(),
                                obligacion.id(),
                                bob("100.00"),
                                bob("0.00"),
                                "BILLETERA_MOVIL",
                                "ref-" + UUID.randomUUID(),
                                Optional.empty(),
                                true),
                        contextoDe(usuario)))
                .pagoId();
    }

    private UUID pide(UUID quien, UUID pago, String monto) {
        return transaccion
                .execute(t -> reembolsoCU.solicitar(
                        new EntradaReembolso(
                                pago, bob(monto), "DUPLICADO", UUID.randomUUID().toString()),
                        contextoDe(quien)))
                .reembolsoId();
    }

    private void rechaza(UUID quien, UUID reembolso, boolean delCargo) {
        comoServicio(() -> {
            rechazo.rechazar(reembolso, MOTIVO, delCargo, delCargo ? responsable(quien) : contextoDe(quien));
            return null;
        });
    }

    private void falla(String codigo, org.assertj.core.api.ThrowableAssert.ThrowingCallable acto) {
        assertThatThrownBy(acto).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }

    private int historial(UUID reembolso, String estado) {
        return contar(
                "SELECT count(*)::int FROM aportes.historial_estado_reembolso WHERE reembolso_id = ? AND estado_nuevo = ?",
                reembolso,
                estado);
    }

    @Test
    @DisplayName("Dado un reembolso SOLICITADO · Cuando otra persona del cargo lo rechaza con su motivo"
            + " · Entonces queda RECHAZADO sin asiento y su importe se puede volver a pedir")
    void loRechazaOtra() {
        UUID duena = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID pago = pagoDe(duena);
        UUID reembolso = pide(duena, pago, "100.00");
        falla("AP-CU19-02", () -> pide(duena, pago, "1.00"));

        rechaza(otra, reembolso, true);
        rechaza(otra, reembolso, true); // el mismo pedido otra vez

        assertThat(historial(reembolso, "RECHAZADO")).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad_id = ? AND accion = 'RECHAZO' AND motivo = ?",
                        reembolso,
                        MOTIVO))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.reembolso_ejecutado' AND agregado_id = ?",
                        reembolso))
                .isZero();
        falla("AP-CU19-03", () -> transaccion.execute(t -> aprobacionCU.aprobar(reembolso, responsable(otra))));
        falla("AP-CU19-03", () -> rechaza(fixtura.usuario(), reembolso, true));
        // El tope volvio entero: se puede pedir otro por todo el pago.
        assertThat(pide(duena, pago, "100.00")).isNotEqualTo(reembolso);
    }

    @Test
    @DisplayName(
            "rechaza · quien lo pidio lo retira sin ser del cargo; el de otra persona se contesta como inexistente")
    void loRetira() {
        UUID duena = fixtura.usuario();
        UUID reembolso = pide(duena, pagoDe(duena), "40.00");
        falla("AP-CU19-03", () -> rechaza(fixtura.usuario(), reembolso, false));
        assertThat(historial(reembolso, "RECHAZADO")).isZero();

        rechaza(duena, reembolso, false);

        assertThat(historial(reembolso, "RECHAZADO")).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad_id = ? AND accion = 'RECHAZO' AND (valor_nuevo->>'retirado')::boolean",
                        reembolso))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · un motivo corto (AP-CU19-08), y lo ya ejecutado no se rechaza")
    void loQueNoSeRechaza() {
        UUID duena = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID reembolso = pide(duena, pagoDe(duena), "40.00");
        falla(
                "AP-CU19-08",
                () -> comoServicio(() -> {
                    rechazo.rechazar(reembolso, "   no va               ", true, responsable(otra));
                    return null;
                }));
        transaccion.execute(t -> aprobacionCU.aprobar(reembolso, responsable(otra)));
        falla("AP-CU19-03", () -> rechaza(otra, reembolso, true));
    }

    @RepeatedTest(10)
    @DisplayName("concurrencia · rechazar y autorizar a la vez: gana uno solo y el otro se entera")
    void aLaVez() throws Exception {
        UUID duena = fixtura.usuario();
        UUID una = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID reembolso = pide(duena, pagoDe(duena), "40.00");
        List<Callable<Boolean>> dos = List.of(
                () -> gana(() -> rechaza(una, reembolso, true)),
                () -> gana(() -> transaccion.execute(t -> aprobacionCU.aprobar(reembolso, responsable(otra)))));
        int ganaron = 0;
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (var f : hilos.invokeAll(dos)) {
                ganaron += f.get() ? 1 : 0;
            }
        }
        assertThat(ganaron).isEqualTo(1);
        assertThat(historial(reembolso, "RECHAZADO") + historial(reembolso, "EJECUTADO"))
                .isEqualTo(1);
    }

    private static boolean gana(Runnable acto) {
        try {
            acto.run();
            return true;
        } catch (ErrorDeNegocio perdio) {
            assertThat(perdio.codigo().valor()).isEqualTo("AP-CU19-03");
            return false;
        }
    }
}
