package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU21EmitirOrdenDeCobro;
import bo.aportaya.aportes.aplicacion.CU21EmitirOrdenDeCobro.Entrada;
import bo.aportaya.aportes.dominio.VigenciaDeOrdenDeCobro;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S1.M1 · la orden de cobro en tres niveles (regla 65): correcto, borde del vencimiento e inválido.
 * Contra la base real; el reloj es fijo para que el borde sea exacto.
 */
class OrdenCobroRepositorioTest extends BaseDeAportes {

    private static final Instant T0 = Instant.parse("2026-12-09T12:00:00Z");
    private static final Duration VIGENCIA = Duration.ofMinutes(30);

    private final OrdenCobroRepositorio ordenes = new OrdenCobroRepositorio();

    @AfterEach
    void limpiar() {
        dslFixtura.execute("DELETE FROM aportes.orden_cobro");
        fixtura.limpiar();
    }

    private CU21EmitirOrdenDeCobro emisor(Instant ahora) {
        return new CU21EmitirOrdenDeCobro(
                new Datos(dsl),
                ordenes,
                Reloj.fijo(ahora),
                new bo.aportaya.aportes.infraestructura.ObligacionRepositorio(),
                ComisionDoble.sinComision(ahora));
    }

    private ContextoSesion ctx(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private Entrada entrada(UUID obligacion, UUID proveedor, String monto, String ref, String clave) {
        return new Entrada(
                obligacion, proveedor, Dinero.de(monto, Moneda.BOB), ref, clave, VIGENCIA, UUID.randomUUID());
    }

    private boolean pagar(UUID id, Instant ahora) {
        return transaccion.execute(t -> ordenes.marcarPagadaSiVigente(dsl, id, ahora.atOffset(ZoneOffset.UTC)));
    }

    @Test
    @DisplayName("correcto: emite la orden GENERADA con vencimiento = emisión + vigencia")
    void emiteConVencimiento() {
        UUID usuario = fixtura.usuario();
        var ob = fixtura.obligacion(usuario, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);

        var o = transaccion.execute(
                t -> emisor(T0).emitir(entrada(ob.id(), prov, "500.00", "ref-oc-1", "k-1"), ctx(usuario)));

        assertThat(o.estado()).isEqualTo("GENERADA");
        assertThat(o.monto()).isEqualByComparingTo("500.00");
        assertThat(o.expiraEn().toInstant()).isEqualTo(T0.plus(VIGENCIA));
    }

    @Test
    @DisplayName("límite: repetir la misma clave devuelve la misma orden y no duplica la fila")
    void mismaClaveEsIdempotente() {
        UUID usuario = fixtura.usuario();
        var ob = fixtura.obligacion(usuario, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);

        var a = transaccion.execute(
                t -> emisor(T0).emitir(entrada(ob.id(), prov, "500.00", "ref-oc-2", "k-2"), ctx(usuario)));
        var b = transaccion.execute(
                t -> emisor(T0).emitir(entrada(ob.id(), prov, "500.00", "ref-oc-2b", "k-2"), ctx(usuario)));

        assertThat(b.id()).isEqualTo(a.id());
        assertThat(dslFixtura.fetchCount(
                        org.jooq.impl.DSL.table(org.jooq.impl.DSL.name("aportes", "orden_cobro")),
                        org.jooq.impl.DSL.field("obligacion_id").eq(ob.id())))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("límite: un instante antes del vencimiento se paga; en el instante exacto ya no")
    void bordeDelVencimiento() {
        UUID usuario = fixtura.usuario();
        var ob = fixtura.obligacion(usuario, "100.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        var vence = T0.plus(VIGENCIA);

        var o1 = transaccion.execute(
                t -> emisor(T0).emitir(entrada(ob.id(), prov, "100.00", "ref-oc-3", "k-3"), ctx(usuario)));
        assertThat(pagar(o1.id(), vence.minusNanos(1_000))).isTrue();
        assertThat(ordenes.porReferencia(dsl, "ref-oc-3").orElseThrow().estado())
                .isEqualTo("PAGADA");

        var ob2 = fixtura.obligacion(usuario, "100.00", 11);
        var o2 = transaccion.execute(
                t -> emisor(T0).emitir(entrada(ob2.id(), prov, "100.00", "ref-oc-4", "k-4"), ctx(usuario)));
        assertThat(pagar(o2.id(), vence)).isFalse();
        assertThat(ordenes.porReferencia(dsl, "ref-oc-4").orElseThrow().estado())
                .isEqualTo("GENERADA");
        assertThat(VigenciaDeOrdenDeCobro.aceptaPagos("GENERADA", vence, vence)).isFalse();
    }

    @Test
    @DisplayName("inválido: orden vencida no acepta pagos, se marca EXPIRADA y tampoco se paga después")
    void ordenVencidaNoAceptaPagos() {
        UUID usuario = fixtura.usuario();
        var ob = fixtura.obligacion(usuario, "100.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        var o = transaccion.execute(
                t -> emisor(T0).emitir(entrada(ob.id(), prov, "100.00", "ref-oc-5", "k-5"), ctx(usuario)));

        var tarde = T0.plus(VIGENCIA).plusSeconds(1);
        assertThat(pagar(o.id(), tarde)).isFalse();
        int n = transaccion.execute(t -> ordenes.expirarVencidas(dsl, tarde.atOffset(ZoneOffset.UTC)));
        assertThat(n).isEqualTo(1);
        assertThat(pagar(o.id(), T0)).isFalse();
    }

    @Test
    @DisplayName(
            "inválido: una orden pagada no se paga dos veces; clave con otro monto, sin vigencia o sin clave fallan")
    void invalidos() {
        UUID usuario = fixtura.usuario();
        var ob = fixtura.obligacion(usuario, "100.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        var o = transaccion.execute(
                t -> emisor(T0).emitir(entrada(ob.id(), prov, "100.00", "ref-oc-6", "k-6"), ctx(usuario)));
        assertThat(pagar(o.id(), T0)).isTrue();
        assertThat(pagar(o.id(), T0)).isFalse();

        assertThatThrownBy(() -> transaccion.execute(
                        t -> emisor(T0).emitir(entrada(ob.id(), prov, "999.00", "ref-oc-6", "k-6"), ctx(usuario))))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() ->
                        new Entrada(ob.id(), prov, Dinero.de("1.00", Moneda.BOB), "r", "k", Duration.ZERO, usuario))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Entrada(ob.id(), prov, Dinero.de("1.00", Moneda.BOB), "r", " ", VIGENCIA, usuario))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
