package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCobro;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Caso;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.EntradaAnulacion;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Movimiento;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Resultado;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import bo.aportaya.erp.infraestructura.HechosPorInformarRepositorio;
import bo.aportaya.erp.infraestructura.ListadoDeCuentasPorCobrarRepositorio;
import bo.aportaya.erp.infraestructura.ListadoDeCuentasPorCobrarRepositorio.CuentaPorCobrar;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** CU-210 · Anular un cobro: dos personas que no lo registraron ni abrieron su cuenta, y un solo hecho para el libro. */
class CU210AnularCobroTest extends EscenarioDeAnulacion {

    private ContextoSesion abre;
    private ContextoSesion cobra;
    private UUID cuenta;

    @BeforeEach
    void cuentaDeCien() {
        abre = contextoDe(fixtura.usuario());
        cobra = contextoDe(fixtura.usuario());
        cuenta = transaccion.execute(t -> cobroCU.abrir(
                new EntradaCuenta("OTRO", UUID.randomUUID(), null, new BigDecimal("100.00"), "BOB", enPeriodo(2)),
                abre));
    }

    private EntradaCobro cobro(String monto) {
        return new EntradaCobro(cuenta, new BigDecimal(monto), "TRANSFERENCIA", UUID.randomUUID());
    }

    private UUID cobrar(EntradaCobro entrada) {
        return transaccion.execute(t -> cobroCU.cobrar(entrada, cobra)).cobroId();
    }

    private CuentaPorCobrar enLista() {
        return transaccion.execute(t -> new ListadoDeCuentasPorCobrarRepositorio()
                        .cuentasPorCobrar(
                                dslFixtura,
                                pide.usuarioId(),
                                List.of("PENDIENTE", "COBRADA_PARCIAL", "COBRADA", "ANULADA"),
                                null,
                                null,
                                10000)
                        .stream()
                        .filter(c -> c.id().equals(cuenta))
                        .findFirst()
                        .orElseThrow());
    }

    private Movimiento listado(UUID cobro) {
        return transaccion.execute(t -> cu210.cobrosDe(cuenta, pide)).stream()
                .filter(m -> m.id().equals(cobro))
                .findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName("Dado un cobro que nunca entró · Cuando una persona pide anularlo y otra lo confirma · Entonces la"
            + " cuenta vuelve a deberlo, el cobro sigue registrado y el libro recibe un solo hecho para revertir")
    void vuelveADeber() {
        var entrada = cobro("100.00");
        UUID cobro = cobrar(entrada);
        assertThat(enLista().estado()).isEqualTo("COBRADA");

        pedir(Tipo.COBRO, cobro, pide);
        assertThat(enLista().estado()).as("mientras espera sigue cobrada").isEqualTo("COBRADA");
        assertThat(listado(cobro).estado()).isEqualTo("ANULACION_PENDIENTE");
        assertThat(anulados(cobro)).isZero();
        resolver(Tipo.COBRO, cobro, Resultado.CONFIRMADA, confirma);

        assertThat(enLista().estado()).isEqualTo("PENDIENTE");
        assertThat(enLista().saldo()).isEqualByComparingTo("100.00");
        assertThat(listado(cobro).estado()).isEqualTo("ANULADO");
        assertThat(listado(cobro).anulacionSinAsentar()).isTrue();
        enlazar("COBRO_ERP", cobro, "ANULACION");
        assertThat(listado(cobro).anulacionSinAsentar()).isFalse();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM erp.evento_dominio
                         WHERE tipo = 'erp.hecho_contable_anulado' AND agregado_id = ?
                           AND payload->>'hecho' = 'COBRO_REGISTRADO' AND payload->>'origenTipo' = 'COBRO_ERP'
                        """,
                        cobro))
                .isEqualTo(1);

        // Repetir el cobro anulado no responde «cobrado»; uno nuevo entra por el saldo entero.
        rechaza(7, () -> cobrar(entrada));
        cobrar(cobro("100.00"));
        assertThat(enLista().estado()).isEqualTo("COBRADA");
        rechaza(2, () -> pedir(Tipo.COBRO, cobro, pide));
    }

    @Test
    @DisplayName("Dada una anulación de cobro pedida por Ana · Cuando la confirma Ana, quien registró el cobro o quien"
            + " abrió la cuenta · Entonces el sistema devuelve MISMA_PERSONA y el cobro sigue vigente")
    void otraPersona() {
        UUID cobro = cobrar(cobro("40.00"));
        pedir(Tipo.COBRO, cobro, pide);
        for (var quien : List.of(pide, cobra, abre)) {
            rechaza(4, () -> resolver(Tipo.COBRO, cobro, Resultado.CONFIRMADA, quien));
        }
        assertThat(enLista().cobrado()).isEqualByComparingTo("40.00");
        resolver(Tipo.COBRO, cobro, Resultado.DESCARTADA, pide);
        assertThat(listado(cobro).estado()).isEqualTo("VIGENTE");
    }

    @Test
    @DisplayName(
            "rechaza por R-CTB-18 confirmar la anulacion de un cobro de antes que no dice quien lo registro, y la de"
                    + " un pago cuya factura no dice quien la cargo")
    void sinAutor() {
        UUID viejo = UUID.randomUUID();
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            dslFixtura.execute(
                    """
                    INSERT INTO erp.cobro_cuenta_por_cobrar
                        (id, cuenta_por_cobrar_id, monto, moneda, fecha_cobro, forma_cobro)
                    VALUES (?, ?, 40, 'BOB', now(), 'TRANSFERENCIA')
                    """,
                    viejo,
                    cuenta);
        });
        pedir(Tipo.COBRO, viejo, pide);
        rechaza(11, () -> resolver(Tipo.COBRO, viejo, Resultado.CONFIRMADA, confirma));
        resolver(Tipo.COBRO, viejo, Resultado.DESCARTADA, confirma);
        assertThat(listado(viejo).estado()).isEqualTo("VIGENTE");

        UUID factura = aprobada(factura("30.00", enPeriodo(1))).facturaId();
        pagar(pago(factura, "30.00"));
        UUID pago = pagoDe(factura);
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            dslFixtura.execute("UPDATE erp.factura_proveedor SET registrada_por = NULL WHERE id = ?", factura);
        });
        pedir(Tipo.PAGO, pago, pide);
        rechaza(11, () -> resolver(Tipo.PAGO, pago, Resultado.CONFIRMADA, confirma));
    }

    @Test
    @DisplayName("rechaza por R-CTB-18 un cobro sin caso, con el caso de un pago, sin su devolucion o que no existe")
    void faltanDatos() {
        UUID cobro = cobrar(cobro("40.00"));
        var malas = List.of(
                new EntradaAnulacion(Tipo.COBRO, cobro, "Error", Optional.empty(), Optional.empty()),
                new EntradaAnulacion(Tipo.COBRO, cobro, "Error", Optional.of(Caso.NUNCA_SALIO), Optional.empty()),
                new EntradaAnulacion(Tipo.COBRO, cobro, "Error", Optional.of(Caso.DINERO_VOLVIO), Optional.empty()),
                new EntradaAnulacion(Tipo.PAGO, cobro, "Error", Optional.of(Caso.NUNCA_ENTRO), Optional.empty()));
        for (var mala : malas.subList(0, 3)) {
            rechaza(5, () -> transaccion.execute(t -> cu210.pedir(mala, pide)));
        }
        rechaza(1, () -> transaccion.execute(t -> cu210.pedir(malas.get(3), pide)));
        rechaza(1, () -> pedir(Tipo.COBRO, UUID.randomUUID(), pide));
    }

    @Test
    @DisplayName("compensa: con sus cobros anulados, la cuenta mal abierta ya se puede anular")
    void despuesLaCuenta() {
        UUID uno = cobrar(cobro("40.00"));
        UUID dos = cobrar(cobro("10.00"));
        anular(Tipo.COBRO, uno);
        rechaza(3, () -> pedir(Tipo.CUENTA_POR_COBRAR, cuenta, pide));
        anular(Tipo.COBRO, dos);
        anular(Tipo.CUENTA_POR_COBRAR, cuenta);
        assertThat(enLista().estado()).isEqualTo("ANULADA");
        assertThat(anulados(cuenta) + anulados(uno) + anulados(dos)).isEqualTo(3);
    }

    @Test
    @DisplayName("cuadre · un cobro de antes, anulado sin haberse informado, no se informa nunca")
    void nuncaInformado() {
        UUID viejo = cobrar(cobro("40.00"));
        dslFixtura.execute("DELETE FROM erp.evento_dominio WHERE agregado_id = ?", viejo);
        assertThat(sinInformar(viejo)).isTrue();
        anular(Tipo.COBRO, viejo);
        assertThat(sinInformar(viejo)).isFalse();
        assertThat(anulados(viejo)).isZero();
    }

    private boolean sinInformar(UUID cobro) {
        return transaccion
                .execute(t -> new HechosPorInformarRepositorio().sinInformar(dslFixtura, Optional.empty(), 100000))
                .stream()
                .anyMatch(p -> p.id().equals(cobro));
    }

    @RepeatedTest(5)
    @DisplayName(
            "concurrencia: dos personas confirman a la vez el mismo cobro, queda una y un solo hecho para el libro")
    void dosConfirmaciones() {
        UUID cobro = cobrar(cobro("100.00"));
        pedir(Tipo.COBRO, cobro, pide);
        var otra = contextoDe(fixtura.usuario());
        var barrera = new CyclicBarrier(2);
        long entraron = List.of(confirma, otra).stream()
                .map(quien -> CompletableFuture.supplyAsync(() -> {
                    try {
                        barrera.await();
                        resolver(Tipo.COBRO, cobro, Resultado.CONFIRMADA, quien);
                        return true;
                    } catch (bo.aportaya.plataforma.dominio.ErrorDeNegocio e) {
                        return false;
                    } catch (InterruptedException | java.util.concurrent.BrokenBarrierException e) {
                        throw new IllegalStateException(e);
                    }
                }))
                .toList()
                .stream()
                .filter(CompletableFuture::join)
                .count();
        assertThat(entraron).isEqualTo(1);
        assertThat(anulados(cobro)).isEqualTo(1);
    }
}
