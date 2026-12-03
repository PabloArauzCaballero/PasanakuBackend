package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU100EmitirAvisoDePagoSimulado;
import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Resultado;
import bo.aportaya.aportes.aplicacion.CU100SimularPagosDePasarela;
import bo.aportaya.aportes.aplicacion.CU100SimularPagosDePasarela.EstadoAviso;
import bo.aportaya.aportes.aplicacion.CU100SimularPagosDePasarela.EstadoDelLote;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.PertenenciaDelParticipante;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.EstadoDelParticipanteRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.PagosSimuladosRepositorio;
import bo.aportaya.aportes.infraestructura.pasarela.simulada.PasarelaSimulada;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-18 · los botones de la pasarela SIMULADA contra PostgreSQL real, el DOBLE de la pasarela y el DOBLE declarado de
 * {@code grupos} (regla 65, tres niveles). Cada aviso recorre el camino real: el doble firma, CU-100 verifica, deduplica
 * y concilia. No prueba ningun proveedor real.
 */
class CU100Rev18AtaquePasarelaSimuladaTest extends BaseDeAportes {

    private static final String PROVEEDOR = "QR_TEST";

    /** Doble de grupos: de quien es cada participante (lo que afirma {@code /grupos/obligaciones/admisibilidad}). */
    private static final class GruposDoble implements HechosDeGrupos {
        final Map<UUID, UUID> duenoDe = new ConcurrentHashMap<>();
        volatile UUID preguntaDe;

        @Override
        public Optional<Admisibilidad> admisibilidad(UUID participanteId, UUID periodoId) {
            return Optional.of(
                    new Admisibilidad(preguntaDe != null && preguntaDe.equals(duenoDe.get(participanteId)), true));
        }
    }

    private PasarelaSimulada pasarela;
    private GruposDoble grupos;
    private CU100SimularPagosDePasarela simulacion;

    @BeforeEach
    void preparar() {
        pasarela = new PasarelaSimulada(
                codigo -> Optional.of(SECRETO_DE_PRUEBA), Reloj.delSistema(), new ObjectMapper(), PROVEEDOR);
        grupos = new GruposDoble();
        simulacion = simulacionCon(pasarela);
        fixtura.proveedor(PROVEEDOR, false, 1);
    }

    private CU100SimularPagosDePasarela simulacionCon(PasarelaSimulada doble) {
        // Sin Spring no hay proxy de @Transactional: se abre la transaccion como la abriria el proxy en produccion.
        var avisos =
                new CU100EmitirAvisoDePagoSimulado(
                        doble, doble, webhookCU, new AuditoriaRepositorio(), new Datos(dsl), Reloj.delSistema()) {
                    @Override
                    public Resultado emitir(
                            String referenciaProveedor, bo.aportaya.plataforma.dominio.ContextoSesion ctx) {
                        return transaccion.execute(t -> super.emitir(referenciaProveedor, ctx));
                    }
                };
        var pertenencia = new PertenenciaDelParticipante(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new EstadoDelParticipanteRepositorio(),
                new ObligacionRepositorio(),
                new PagoRepositorio(),
                grupos);
        return new CU100SimularPagosDePasarela(
                new Datos(dsl), new PagosSimuladosRepositorio(), doble, avisos, pertenencia);
    }

    @AfterEach
    void limpiar() {
        dsl.execute("DELETE FROM aportes.webhook_pasarela");
        fixtura.limpiar();
    }

    private record Pagado(UUID usuario, UUID pagoId, UUID grupoId, UUID periodoId) {}

    /** CU-21 con la pasarela simulada: el pago queda con la referencia de una orden del doble, PENDIENTE de aviso. */
    private Pagado pagar(UUID usuario, UUID obligacionId, UUID participanteId) {
        grupos.duenoDe.put(participanteId, usuario);
        var cu = new CU21PagarConSaldo(
                new Datos(dsl), new ObligacionRepositorio(), new PagoRepositorio(), cobroCU, pasarela);
        UUID pagoId = transaccion
                .execute(t -> cu.pagarConSaldo(
                        "sim-" + obligacionId, obligacionId, Optional.empty(), true, contextoDe(usuario)))
                .pagoId();
        var fila =
                dsl.fetchOne("SELECT grupo_id, periodo_id FROM aportes.obligacion_aporte WHERE id = ?", obligacionId);
        return new Pagado(usuario, pagoId, fila.get(0, UUID.class), fila.get(1, UUID.class));
    }

    private Pagado pagoPropio(String monto) {
        UUID usuario = fixtura.usuario();
        var obligacion = fixtura.obligacion(usuario, monto, 10);
        return pagar(usuario, obligacion.id(), obligacion.participanteId());
    }

    /** Otra persona en el MISMO grupo y periodo (cupo 2), con su pago: para el lote. */
    private Pagado vecinoDe(Pagado p, String monto) {
        UUID usuario = fixtura.usuario();
        UUID participante = UUID.randomUUID();
        UUID cupo = UUID.randomUUID();
        UUID obligacion = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.participante (id, grupo_id, usuario_id, estado, es_organizador, fecha_ingreso,
                    reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                VALUES (?, ?, ?, 'ACTIVO', false, now(), 50, 0, 0)""",
                participante,
                p.grupoId(),
                usuario);
        dslFixtura.execute(
                """
                INSERT INTO grupos.cupo (id, grupo_id, numero, participante_id, estado, fraccion, asignado_en)
                VALUES (?, ?, 2, ?, 'OCUPADO', 1.0, now())""",
                cupo,
                p.grupoId(),
                participante);
        dslFixtura.execute(
                """
                INSERT INTO aportes.obligacion_aporte (id, grupo_id, periodo_id, cupo_id, participante_id, tipo,
                    monto_esperado, moneda, monto_pagado, monto_recargo, monto_condonado, monto_cubierto_garantia,
                    estado, fecha_vencimiento, fecha_fin_gracia, dias_mora, version)
                VALUES (?, ?, ?, ?, ?, 'APORTE_PERIODICO', ?::numeric, 'BOB', 0, 0, 0, 0, 'PENDIENTE',
                    current_date + 10, current_date + 10, 0, 0)""",
                obligacion,
                p.grupoId(),
                p.periodoId(),
                cupo,
                participante,
                monto);
        return pagar(usuario, obligacion, participante);
    }

    private int webhooks() {
        return contar("SELECT count(*)::int FROM aportes.webhook_pasarela");
    }

    /**
     * REV-18 (revisora independiente) · ataque: doble clic SIMULTANEO del dueno (dos peticiones en paralelo, no en
     * serie). Lo que no se negocia: una sola fila de webhook y ningun estado PROCESADO duplicado. Se registra que
     * devuelve el segundo (DUPLICADO o excepcion por uq_webhook_idem).
     */
    @Test
    @DisplayName("REV-18 ataque: dos clics en paralelo del dueno -> una sola fila de webhook")
    void dobleClicConcurrente() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            Pagado p = pagoPropio("100.00");
            grupos.preguntaDe = p.usuario();
            var largada = new CountDownLatch(1);
            var hilos = Executors.newFixedThreadPool(2);
            List<Future<String>> futuros = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                futuros.add(hilos.submit(() -> {
                    largada.await();
                    try {
                        return simulacion
                                .avisarMio(p.pagoId(), contextoDe(p.usuario()))
                                .orElseThrow()
                                .estado()
                                .name();
                    } catch (RuntimeException e) {
                        return "EXCEPCION:" + e.getClass().getSimpleName();
                    }
                }));
            }
            largada.countDown();
            List<String> estados = new ArrayList<>();
            for (var f : futuros) {
                estados.add(f.get());
            }
            hilos.shutdown();
            System.out.println("REV18 vuelta " + vuelta + " estados=" + estados);
            assertThat(contar("SELECT count(*)::int FROM aportes.webhook_pasarela WHERE pago_id = ?", p.pagoId()))
                    .isEqualTo(1);
            assertThat(estados.stream().filter("PROCESADO"::equals).count()).isEqualTo(1);
            dsl.execute("DELETE FROM aportes.webhook_pasarela");
        }
    }

    @Test
    @DisplayName("REV-18 ataque: lote TODOS dos veces en paralelo -> cada pago con una sola fila")
    void loteConcurrente() throws Exception {
        Pagado a = pagoPropio("100.00");
        Pagado b = vecinoDe(a, "100.00");
        var admin = contextoDe(fixtura.usuario());
        var largada = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(2);
        List<Future<String>> futuros = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futuros.add(hilos.submit(() -> {
                largada.await();
                try {
                    return simulacion
                            .avisarLote(a.grupoId(), a.periodoId(), Optional.empty(), admin)
                            .toString();
                } catch (RuntimeException e) {
                    return "EXCEPCION:" + e.getClass().getSimpleName();
                }
            }));
        }
        largada.countDown();
        for (var f : futuros) {
            System.out.println("REV18 lote " + f.get());
        }
        hilos.shutdown();
        assertThat(contar("SELECT count(*)::int FROM aportes.webhook_pasarela WHERE pago_id = ?", a.pagoId()))
                .isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM aportes.webhook_pasarela WHERE pago_id = ?", b.pagoId()))
                .isEqualTo(1);
    }

    /**
     * REV-18 · ataque R18-03: un pago cuyo aviso quedo DESCARTADO (aca: el doble avisa con OTRO monto y la MISMA clave
     * de evento que usa el boton). El lote TODOS lo vuelve a mandar y responde DUPLICADO, que el backoffice rotula «Ya
     * estaba confirmado (no se duplico)» aunque el pago NUNCA se confirmo.
     */
    @Test
    @DisplayName(
            "REV-18 ataque: aviso DESCARTADO -> el lote lo reenvia y vuelve DUPLICADO; el pago sigue sin confirmar")
    void descartadoSaleComoDuplicado() {
        Pagado p = pagoPropio("100.00");
        String ref = dsl.fetchOne("SELECT referencia_proveedor FROM aportes.pago WHERE id = ?", p.pagoId())
                .get(0, String.class);
        var malo = pasarela.emitirWebhookDePago(ref, "sim-evt-" + ref, Dinero.de("99.00", Moneda.BOB));
        var r0 = transaccion.execute(
                t -> webhookCU.recibir(new bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Entrada(
                        malo.proveedorCodigo(), malo.cuerpoCrudo(), malo.firma(), malo.timestamp())));
        var operador = contextoDe(fixtura.usuario());
        var antes = simulacion.delGrupo(p.grupoId(), Optional.of(p.periodoId()), operador);
        var lote = simulacion.avisarLote(p.grupoId(), p.periodoId(), Optional.empty(), operador);
        var despues = simulacion.delGrupo(p.grupoId(), Optional.of(p.periodoId()), operador);
        System.out.println("REV18 descartado: primer aviso=" + r0.estado() + " antes="
                + antes.get(0).estadoAviso() + " lote=" + lote + " despues="
                + despues.get(0).estadoAviso());
        assertThat(r0.estado()).isEqualTo(Resultado.Estado.DESCARTADO);
        assertThat(lote).extracting(x -> x.estado()).containsExactly(EstadoDelLote.DUPLICADO);
        assertThat(despues.get(0).estadoAviso()).isEqualTo(EstadoAviso.DESCARTADO);
    }
}
