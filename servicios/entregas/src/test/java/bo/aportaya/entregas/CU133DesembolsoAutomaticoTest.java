package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28RecibirAvisoDelProveedor;
import bo.aportaya.entregas.aplicacion.DesembolsoAutomatico.Resultado;
import bo.aportaya.entregas.aplicacion.EntregaAutomatica;
import bo.aportaya.entregas.dominio.FirmaDelAvisoDeDesembolso;
import bo.aportaya.entregas.infraestructura.ProveedorDeDesembolsoSimulado;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S2.M1 (supuesto a confirmar con Pablo) · la maquina de estados de la entrega SIN pasos humanos, contra la base
 * REAL: pozo completo → fondeo → autorizacion por SISTEMA → orden de desembolso → enviada → acreditada por el aviso
 * FIRMADO del proveedor. Dobles declarados (regla 65): aportes, la medida de identidad, el metodo y el proveedor de las
 * ordenes (DECISION_REQUIRED), y el proveedor de pago, que solo avisa (D30: beta con pagos simulados). Lo que pasa
 * aca vale contra esos dobles, no contra el colaborador real.
 *
 * <p>Tres niveles: correcto (saga completa), limite (doble disparo, dos replicas a la vez, cuenta en enfriamiento que
 * sale sola del enfriamiento) e invalido (recaudo que ya no esta completo, cuenta no verificada o ajena, medida
 * vigente, aportes caido, validacion bloqueante, sesiones que no son de sistema).
 */
class CU133DesembolsoAutomaticoTest extends BaseDeSagaAutomatica {

    private static final String SECRETO = "secreto-de-prueba-sintetico";

    @Test
    @DisplayName(
            "correcto: pozo completo → fondeo → autoriza el sistema → orden enviada → el aviso firmado la acredita, con su asiento que cuadra")
    void sagaCompleta() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        UUID cuenta = cuentaDelBeneficiario(c, true);

        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(EntregaAutomatica.Resultado.ORDENADA);

        UUID entrega = entregaDe(c);
        UUID orden = ordenDe(c);
        // Autorizada por el SISTEMA: ninguna persona firmo (autorizada_por y ejecutada_por quedan nulas, son FK a
        // usuarios).
        assertThat(estadoDeLaEntrega(c)).isEqualTo("AUTORIZADA");
        assertThat(dslFixtura.fetchValue("SELECT autorizada_por FROM entregas.entrega_fondo WHERE id = ?", entrega))
                .isNull();
        assertThat(dslFixtura.fetchValue("SELECT ejecutada_por FROM entregas.entrega_fondo WHERE id = ?", entrega))
                .isNull();
        assertThat(texto(
                        "SELECT motivo FROM entregas.historial_estado_entrega WHERE entrega_id = ? AND estado_nuevo = 'AUTORIZADA'",
                        entrega))
                .startsWith("Autorizada por el sistema");
        // La orden: una, enviada, por el neto de la entrega, a la cuenta del beneficiario y con la clave del periodo.
        assertThat(ordenes(c)).isEqualTo(1);
        assertThat(texto("SELECT estado FROM entregas.orden_desembolso WHERE id = ?", orden))
                .isEqualTo("ENVIADA_A_PROVEEDOR");
        assertThat(dslFixtura.fetchValue("SELECT cuenta_destino_id FROM entregas.orden_desembolso WHERE id = ?", orden))
                .isEqualTo(cuenta);
        assertThat(texto("SELECT clave_idempotencia FROM entregas.orden_desembolso WHERE id = ?", orden))
                .isEqualTo("desembolso-auto-" + c.e().periodoId());
        assertThat(numero("SELECT monto FROM entregas.orden_desembolso WHERE id = ?", orden))
                .isEqualByComparingTo("6000.00");
        assertThat(estadoDeLaSaga(c)).isEqualTo("COMPLETADA");
        assertThat(eventos("entregas.entrega_autorizada", entrega)).isEqualTo(1);
        assertThat(eventos("entregas.desembolso_ordenado", orden)).isEqualTo(1);

        // Todavia NO es plata acreditada: solo el aviso firmado del proveedor la acredita.
        assertThat(estadoDeLaEntrega(c)).isNotEqualTo("ENTREGADA");
        var receptor = new CU28RecibirAvisoDelProveedor(
                new ProveedorDeDesembolsoSimulado(SECRETO), desembolsoCU, devolucionCU, Reloj.delSistema());
        String ts = Long.toString(java.time.Instant.now().getEpochSecond());
        String cuerpo =
                "{\"eventoId\":\"ev-%s\",\"ordenId\":\"%s\",\"exitoso\":true,\"referencia\":\"ref-sintetica\",\"monto\":\"6000.00\",\"moneda\":\"BOB\"}"
                        .formatted(orden, orden);
        var salida = transaccion.execute(t -> receptor.recibir(new CU28RecibirAvisoDelProveedor.Entrada(
                ts, cuerpo, FirmaDelAvisoDeDesembolso.firmar(ts, cuerpo, SECRETO))));
        assertThat(salida.estadoDeLaOrden()).isEqualTo("ACREDITADA");
        assertThat(estadoDeLaEntrega(c)).isEqualTo("ENTREGADA");

        // El asiento que viaja en desembolso_acreditado (el mayor lo escribe nucleo-financiero): cuadra por
        // construccion.
        var partidas = dslFixtura.fetch(
                """
                SELECT p->>'cuenta' AS cuenta, (p->>'debe')::numeric AS debe, (p->>'haber')::numeric AS haber
                  FROM entregas.evento_dominio e, jsonb_array_elements(e.payload->'asiento'->'partidas') p
                 WHERE e.tipo = 'entregas.desembolso_acreditado' AND e.agregado_id = ?
                """,
                orden);
        BigDecimal debe = BigDecimal.ZERO;
        BigDecimal haber = BigDecimal.ZERO;
        for (var p : partidas) {
            System.out.println("EVIDENCIA asiento · cuenta=" + p.get("cuenta") + " debe=" + p.get("debe") + " haber="
                    + p.get("haber"));
            debe = debe.add(p.get("debe", BigDecimal.class));
            haber = haber.add(p.get("haber", BigDecimal.class));
        }
        System.out.println("EVIDENCIA asiento · SUMA debe=" + debe + " haber=" + haber + " neto de la entrega=6000.00");
        assertThat(debe).isEqualByComparingTo(haber).isEqualByComparingTo("6000.00");
        assertThat(eventos("entregas.desembolso_acreditado", orden)).isEqualTo(1);
        assertThat(dslFixtura.fetchValue(
                        """
                        SELECT e.payload->>'usuarioId' = t.titular_usuario_id::text
                          FROM entregas.evento_dominio e
                          JOIN entregas.entrega_fondo f ON f.id = (e.payload->>'entregaId')::uuid
                          JOIN entregas.turno_del_grupo t ON t.turno_id = f.turno_id
                         WHERE e.tipo = 'entregas.desembolso_acreditado' AND e.agregado_id = ?
                        """,
                        orden))
                .as("a quien avisarle que cobro")
                .isEqualTo(true);
        System.out.println(
                "EVIDENCIA saga · entrega=" + entrega + " orden=" + orden + " estado_saga=COMPLETADA paso=4");
    }

    @Test
    @DisplayName(
            "limite: doble disparo (el aviso repetido, el barrido y el paso directo) deja UNA autorizacion y UNA orden")
    void dobleDisparo() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        cuentaDelBeneficiario(c, true);
        var aviso = aviso(c, "COMPLETO");

        assertThat(automatica.recibir(aviso)).isEqualTo(EntregaAutomatica.Resultado.ORDENADA);
        assertThat(automatica.recibir(aviso)).isEqualTo(EntregaAutomatica.Resultado.DUPLICADO);
        assertThat(automatica.avanzar(c.e().periodoId())).isEqualTo(EntregaAutomatica.Resultado.SIN_PENDIENTE);
        assertThat(automatica.barrer(Duration.ofMinutes(-1), 10)).isZero();
        assertThat(paso(c)).isEqualTo(Resultado.YA_ORDENADA);
        assertThat(paso(c)).isEqualTo(Resultado.YA_ORDENADA);

        System.out.println("EVIDENCIA doble disparo · ordenes=" + ordenes(c) + " autorizaciones="
                + eventos("entregas.entrega_autorizada", entregaDe(c)) + " ordenados="
                + eventos("entregas.desembolso_ordenado", ordenDe(c)));
        assertThat(ordenes(c)).isEqualTo(1);
        assertThat(eventos("entregas.entrega_autorizada", entregaDe(c))).isEqualTo(1);
        assertThat(eventos("entregas.desembolso_ordenado", ordenDe(c))).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: dos replicas que dan el paso a la vez (sin ShedLock) dejan UNA sola orden viva")
    void dosReplicasALaVez() throws Exception {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        cuentaDelBeneficiario(c, false);
        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(EntregaAutomatica.Resultado.ESPERA_DESTINO);
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET bloqueada_hasta = now() - interval '1 hour' WHERE usuario_id = ?",
                c.usuario());
        UUID entrega = entregaDe(c);

        var pool = Executors.newFixedThreadPool(2);
        var salida = new CountDownLatch(1);
        var resultados = new java.util.concurrent.ConcurrentLinkedQueue<Resultado>();
        for (int i = 0; i < 2; i++) {
            pool.submit(() -> {
                try {
                    salida.await();
                    resultados.add(desembolso.avanzar(
                            entrega,
                            c.e().periodoId(),
                            "BILLETERA_MOVIL",
                            UUID.randomUUID().toString()));
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        }
        salida.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();

        System.out.println("EVIDENCIA dos replicas · resultados=" + resultados + " ordenes=" + ordenes(c));
        assertThat(resultados).containsExactlyInAnyOrder(Resultado.ORDENADA, Resultado.YA_ORDENADA);
        assertThat(ordenes(c)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "limite (91.3.3): con la cuenta en enfriamiento NO se autoriza ni se desembolsa; cuando termina, el barrido ordena el pago")
    void cuentaEnEnfriamientoEsperaYElBarridoLaRetoma() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        UUID cuenta = cuentaDelBeneficiario(c, false);

        assertThat(automatica.recibir(aviso(c, "COMPLETO"))).isEqualTo(EntregaAutomatica.Resultado.ESPERA_DESTINO);

        assertThat(ordenes(c)).isZero();
        assertThat(estadoDeLaEntrega(c)).isEqualTo("PROGRAMADA");
        assertThat(estadoDeLaSaga(c)).isEqualTo("INICIADA");
        assertThat(eventos("entregas.entrega_autorizada", entregaDe(c))).isZero();

        fixtura.fueraDeEnfriamiento(cuenta);
        assertThat(automatica.barrer(Duration.ofMinutes(-1), 10)).isEqualTo(1);

        assertThat(ordenes(c)).isEqualTo(1);
        assertThat(estadoDeLaSaga(c)).isEqualTo("COMPLETADA");
        System.out.println(
                "EVIDENCIA enfriamiento · antes: ordenes=0 entrega=PROGRAMADA · despues del barrido: ordenes=1");
    }
}
