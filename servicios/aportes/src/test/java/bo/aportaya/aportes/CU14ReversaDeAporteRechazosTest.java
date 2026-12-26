package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU14RevertirAporte.Resultado;
import bo.aportaya.aportes.aplicacion.CU14RevertirAporte.TransaccionReversada;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio.Obligacion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * P-22 · nivel invalido de la reversa CU-14 de un aporte: otro origen, importe o moneda que no coinciden, obligacion
 * inexistente, pago reembolsado o ya compensado, caida a mitad y precondicion del UPDATE. En ninguno la cuota cambia.
 */
class CU14ReversaDeAporteRechazosTest extends BaseDeReversaDeAporte {

    @Test
    @DisplayName("invalido · un reverso que NO es de un aporte (RECARGA) no toca ninguna cuota ni marca la original")
    void otroOrigen() {
        Caso c = pagado("500.00", 10);
        UUID original = UUID.randomUUID();
        var r = new TransaccionReversada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                original,
                "RECARGA",
                c.obligacion(),
                bob("500.00"),
                java.util.Optional.empty());

        assertThat(revertir(r).resultado()).isEqualTo(Resultado.NO_ES_UN_APORTE);

        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");
        assertThat(estadoDelPago(c.pago())).isEqualTo("ACREDITADO");
        assertThat(marcasDeLaOriginal(original)).isZero();
    }

    @Test
    @DisplayName(
            "invalido · un importe que no es el de ningun pago vigente (Bs 400 sobre un pago de Bs 500) no adivina:"
                    + " nada cambia")
    void importeQueNoCoincide() {
        Caso c = pagado("500.00", 10);

        assertThat(revertir(reverso(c.obligacion(), "400.00")).resultado()).isEqualTo(Resultado.SIN_PAGO_QUE_COINCIDA);

        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("500.00");
    }

    @Test
    @DisplayName("invalido · la moneda distinta (USD 500 sobre un pago de Bs 500) no revierte nada (regla 91.1.2)")
    void monedaQueNoCoincide() {
        Caso c = pagado("500.00", 10);
        var r = new TransaccionReversada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "OBLIGACION_APORTE",
                c.obligacion(),
                Dinero.de("500.00", Moneda.USD),
                java.util.Optional.empty());

        assertThat(revertir(r).resultado()).isEqualTo(Resultado.SIN_PAGO_QUE_COINCIDA);

        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");
    }

    @Test
    @DisplayName("invalido · una obligacion que aportes no conoce no rompe el consumidor ni toca nada")
    void obligacionInexistente() {
        Caso c = pagado("500.00", 10);

        assertThat(revertir(reverso(UUID.randomUUID(), "500.00")).resultado())
                .isEqualTo(Resultado.OBLIGACION_INEXISTENTE);

        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");
    }

    @Test
    @DisplayName(
            "invalido · un aviso de antes, que no dice que pago se reverso, no toca uno con reembolso aprobado: queda para una persona")
    void conReembolso() {
        Caso c = pagado("500.00", 10);
        var pedido = transaccion.execute(t -> reembolsoCU.solicitar(
                new EntradaReembolso(c.pago(), bob("100.00"), "DUPLICADO", "reemb-" + UUID.randomUUID()),
                contextoDe(fixtura.usuario())));
        transaccion.execute(t -> aprobacionCU.aprobar(pedido.reembolsoId(), contextoDe(fixtura.usuario())));

        var salida = revertir(reverso(c.obligacion(), "500.00"));

        assertThat(salida.resultado()).isEqualTo(Resultado.NO_REVERTIBLE);
        assertThat(estadoDelPago(c.pago())).isEqualTo("ACREDITADO");
        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO_PARCIAL");

        // R8-27 · la plata ya volvio en el libro: otro reembolso de ese pago no se aprueba.
        var otro = transaccion.execute(t -> reembolsoCU.solicitar(
                new EntradaReembolso(c.pago(), bob("50.00"), "DUPLICADO", "reemb-" + UUID.randomUUID()),
                contextoDe(fixtura.usuario())));
        assertThatThrownBy(() -> transaccion.execute(
                        t -> aprobacionCU.aprobar(otro.reembolsoId(), contextoDe(fixtura.usuario()))))
                .hasMessageContaining("volvio a la billetera");
        assertThat(eventos("aportes.reembolso_ejecutado", otro.reembolsoId())).isZero();
    }

    @Test
    @DisplayName(
            "invalido · un pago ya compensado (aporte_no_aplicado) no se revierte otra vez: la cuota no baja de cero")
    void yaCompensado() {
        Caso c = pagado("500.00", 10);
        compensar(aviso(c));
        assertThat(estadoDe(c.obligacion())).isEqualTo("PENDIENTE");

        assertThat(revertir(reverso(c.obligacion(), "500.00")).resultado()).isEqualTo(Resultado.SIN_PAGO_QUE_COINCIDA);

        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("0.00");
        assertThat(estadoDe(c.obligacion())).isEqualTo("PENDIENTE");
    }

    @Test
    @DisplayName("invalido · si se cae la auditoria a mitad, todo se revierte (pago, cuota y marcas) y el reproceso"
            + " revierte una sola vez")
    void caidaAMitad() {
        Caso c = pagado("500.00", 10);
        var r = reverso(c.obligacion(), "500.00");
        var caida = new AuditoriaRepositorio() {
            @Override
            public UUID registrar(
                    DSLContext d,
                    String entidad,
                    UUID entidadId,
                    String accion,
                    UUID actorUsuarioId,
                    String actorRol,
                    UUID correlationId,
                    String valorAnteriorJson,
                    String valorNuevoJson,
                    String motivo,
                    OffsetDateTime ahora) {
                throw new IllegalStateException("se cayo la bitacora a mitad de la transaccion");
            }
        };

        assertThatThrownBy(() -> transaccion.execute(
                        t -> revertirCU(Reloj.delSistema(), caida).procesar(r)))
                .isInstanceOf(IllegalStateException.class);

        assertThat(estadoDelPago(c.pago())).isEqualTo("ACREDITADO");
        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");
        assertThat(marcasDeLaOriginal(r.transaccionOriginalId())).isZero();
        assertThat(contar("SELECT count(*)::int FROM aportes.evento_consumido WHERE id_evento = ?", r.eventoId()))
                .isZero();

        assertThat(revertir(r).resultado()).isEqualTo(Resultado.REVERTIDO);
        assertThat(revertir(r).resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("invalido · si la cuota cambio despues del candado (version vieja), el UPDATE con precondicion no"
            + " afecta filas y se aborta todo: pago, cuota y marcas quedan como estaban")
    void precondicionDelUpdate() {
        Caso c = pagado("500.00", 10);
        var r = reverso(c.obligacion(), "500.00");
        var conVersionVieja = new ObligacionRepositorio() {
            @Override
            public Optional<Obligacion> bloquear(DSLContext d, UUID obligacionId) {
                return super.bloquear(d, obligacionId)
                        .map(o -> new Obligacion(
                                o.id(),
                                o.grupoId(),
                                o.periodoId(),
                                o.cupoId(),
                                o.participanteId(),
                                o.politicaMoraId(),
                                o.tipo(),
                                o.saldo(),
                                o.estado(),
                                o.vencimiento(),
                                o.finDeGracia(),
                                o.version() - 1));
            }
        };

        assertThatThrownBy(() -> transaccion.execute(
                        t -> revertirCU(Reloj.delSistema(), new AuditoriaRepositorio(), conVersionVieja)
                                .procesar(r)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("reversa abortada");

        assertThat(estadoDelPago(c.pago())).isEqualTo("ACREDITADO");
        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("500.00");
        assertThat(marcasDeLaOriginal(r.transaccionOriginalId())).isZero();

        assertThat(revertir(r).resultado()).isEqualTo(Resultado.REVERTIDO);
        assertThat(estadoDe(c.obligacion())).isEqualTo("PENDIENTE");
    }
}
