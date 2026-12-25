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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-18 · los botones de la pasarela SIMULADA contra PostgreSQL real, el DOBLE de la pasarela y el DOBLE declarado de
 * {@code grupos} (regla 65, tres niveles). Cada aviso recorre el camino real: el doble firma, CU-100 verifica, deduplica
 * y concilia. No prueba ningun proveedor real.
 */
class CU100SimularPagosDePasarelaTest extends BaseDeAportes {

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
        // El aviso es append-only (R-BIL-36): fixtura.limpiar() lo borra con la barrera de prueba abierta.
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
        var fila = dslFixtura.fetchOne(
                "SELECT grupo_id, periodo_id FROM aportes.obligacion_aporte WHERE id = ?", obligacionId);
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

    @Test
    @DisplayName(
            "correcto: el dueno ve SIN_AVISO con el monto exacto, avisa -> PROCESADO, y la relectura dice PROCESADO")
    void duenoAvisaSuPago() {
        Pagado p = pagoPropio("250.00");
        grupos.preguntaDe = p.usuario();

        var antes = simulacion.consultarMio(p.pagoId(), contextoDe(p.usuario())).orElseThrow();
        Resultado r = simulacion.avisarMio(p.pagoId(), contextoDe(p.usuario())).orElseThrow();
        var despues =
                simulacion.consultarMio(p.pagoId(), contextoDe(p.usuario())).orElseThrow();

        assertThat(antes.estadoAviso()).isEqualTo(EstadoAviso.SIN_AVISO);
        assertThat(antes.monto()).isEqualTo(Dinero.de("250.00", Moneda.BOB));
        assertThat(r.estado()).isEqualTo(Resultado.Estado.PROCESADO);
        assertThat(r.pagoId()).isEqualTo(p.pagoId());
        assertThat(despues.estadoAviso()).isEqualTo(EstadoAviso.PROCESADO);
        assertThat(contar(
                        "SELECT count(*)::int FROM comun.bitacora_evento WHERE accion = 'CONCILIACION' AND entidad_id = ?",
                        r.webhookId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("limite: dos clics del dueno -> PROCESADO y DUPLICADO, una sola fila de webhook")
    void dosClicsNoDuplican() {
        Pagado p = pagoPropio("100.00");
        grupos.preguntaDe = p.usuario();

        var primera = simulacion.avisarMio(p.pagoId(), contextoDe(p.usuario())).orElseThrow();
        var segunda = simulacion.avisarMio(p.pagoId(), contextoDe(p.usuario())).orElseThrow();

        assertThat(primera.estado()).isEqualTo(Resultado.Estado.PROCESADO);
        assertThat(segunda.estado()).isEqualTo(Resultado.Estado.DUPLICADO);
        assertThat(segunda.webhookId()).isEqualTo(primera.webhookId());
        assertThat(webhooks()).isEqualTo(1);
    }

    @Test
    @DisplayName("invalido: otra persona no ve ni avisa el pago ajeno (vacio = 404) y no se escribe nada")
    void ajenoNoVeNiAvisa() {
        Pagado p = pagoPropio("100.00");
        UUID otro = fixtura.usuario();
        grupos.preguntaDe = otro;

        assertThat(simulacion.consultarMio(p.pagoId(), contextoDe(otro))).isEmpty();
        assertThat(simulacion.avisarMio(p.pagoId(), contextoDe(otro))).isEmpty();
        assertThat(simulacion.avisarMio(UUID.randomUUID(), contextoDe(otro))).isEmpty();
        assertThat(webhooks()).isZero();
    }

    @Test
    @DisplayName("invalido: pago cuya orden el doble no conoce (reinicio del doble) -> vacio, no se avisa")
    void sinOrdenEnElDoble() {
        Pagado p = pagoPropio("100.00");
        grupos.preguntaDe = p.usuario();
        var reiniciada = simulacionCon(new PasarelaSimulada(
                codigo -> Optional.of(SECRETO_DE_PRUEBA), Reloj.delSistema(), new ObjectMapper(), PROVEEDOR));

        assertThat(reiniciada.consultarMio(p.pagoId(), contextoDe(p.usuario()))).isEmpty();
        assertThat(reiniciada.avisarMio(p.pagoId(), contextoDe(p.usuario()))).isEmpty();
        assertThat(reiniciada.delGrupo(p.grupoId(), Optional.empty(), contextoDe(p.usuario())))
                .isEmpty();
        assertThat(webhooks()).isZero();
    }

    @Test
    @DisplayName("lote correcto + idempotencia: todos -> 2 PROCESADO; de nuevo sin ids -> nada; con ids -> 2 DUPLICADO")
    void loteIdempotente() {
        Pagado a = pagoPropio("300.00");
        Pagado b = vecinoDe(a, "300.00");
        var operador = contextoDe(fixtura.usuario());

        var primero = simulacion.avisarLote(a.grupoId(), a.periodoId(), Optional.empty(), operador);
        var segundo = simulacion.avisarLote(a.grupoId(), a.periodoId(), Optional.empty(), operador);
        var tercero = simulacion.avisarLote(
                a.grupoId(), a.periodoId(), Optional.of(Set.of(a.pagoId(), b.pagoId())), operador);

        assertThat(primero)
                .extracting(r -> r.estado())
                .containsOnly(EstadoDelLote.PROCESADO)
                .hasSize(2);
        assertThat(segundo).isEmpty();
        assertThat(tercero)
                .extracting(r -> r.estado())
                .containsOnly(EstadoDelLote.DUPLICADO)
                .hasSize(2);
        assertThat(webhooks()).isEqualTo(2);
        assertThat(simulacion.delGrupo(a.grupoId(), Optional.of(a.periodoId()), operador))
                .extracting(x -> x.estadoAviso())
                .containsOnly(EstadoAviso.PROCESADO);
    }

    @Test
    @DisplayName(
            "lote invalido: un pago de otro grupo, o de otro periodo del grupo, sale NO_ES_DEL_PERIODO y no se avisa")
    void loteChequeaElObjeto() {
        Pagado a = pagoPropio("300.00");
        Pagado deOtroGrupo = pagoPropio("300.00");
        var operador = contextoDe(fixtura.usuario());

        var resultado =
                simulacion.avisarLote(a.grupoId(), a.periodoId(), Optional.of(Set.of(deOtroGrupo.pagoId())), operador);
        var otroPeriodo = simulacion.avisarLote(
                deOtroGrupo.grupoId(), a.periodoId(), Optional.of(Set.of(deOtroGrupo.pagoId())), operador);

        assertThat(resultado).extracting(r -> r.estado()).containsExactly(EstadoDelLote.NO_ES_DEL_PERIODO);
        assertThat(otroPeriodo).extracting(r -> r.estado()).containsExactly(EstadoDelLote.NO_ES_DEL_PERIODO);
        assertThat(webhooks()).isZero();
        assertThat(simulacion.delGrupo(a.grupoId(), Optional.empty(), operador))
                .extracting(x -> x.pagoId())
                .isEqualTo(List.of(a.pagoId()));
    }
}
