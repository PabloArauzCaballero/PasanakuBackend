package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.IngresoAlFondo.AporteAplicado;
import bo.aportaya.garantia.aplicacion.IngresoAlFondo.Resultado;
import bo.aportaya.garantia.aplicacion.IngresoAlFondo.TransaccionReversada;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/**
 * El recargo por mora y su reverso llegan por dos temas de Kafka, sin orden entre ellos. El fondo tiene que terminar
 * igual siempre: con los dos movimientos y sin la plata que ya se devolvio. Contra PostgreSQL real y con el rol del
 * servicio (ADR-093); {@code dslFixtura} siembra y mira como dueno.
 */
class CU29ReversoAntesDelRecargoTest extends BaseDeRecargoYReverso {

    @Test
    @DisplayName("cuadre: en el orden normal, el recargo y su reverso dejan el fondo en 200 con dos movimientos")
    void ordenNormal() {
        var c = caso();
        anotar(c.recargo());
        assertThat(revertir(c.reverso())).isEqualTo(Resultado.REVERTIDO);
        quedaComoSiNada(c);
    }

    @Test
    @DisplayName("fuera de orden: el reverso llega ANTES que el recargo y el fondo termina en 200, no en 225")
    void ordenInvertido() {
        var c = caso();
        revertir(c.reverso());
        anotar(c.recargo());
        quedaComoSiNada(c);
    }

    @Test
    @DisplayName(
            "evento duplicado: cada uno repetido, con el mismo o con otro eventoId, en cualquier orden, cuenta una vez")
    void duplicadosEnCualquierOrden() {
        for (int semilla = 0; semilla < 40; semilla++) {
            var c = caso();
            var r = c.recargo();
            var v = c.reverso();
            var otroRecargo = new AporteAplicado(
                    UUID.randomUUID(), UUID.randomUUID(), r.transaccionId(), r.grupoId(), r.monto(), r.destino());
            var otroReverso = new TransaccionReversada(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    v.transaccionOriginalId(),
                    v.transaccionReversoId(),
                    Optional.of("OBLIGACION_APORTE"));
            List<Callable<Resultado>> llegadas = new ArrayList<>(List.of(
                    () -> anotar(r),
                    () -> anotar(r),
                    () -> anotar(otroRecargo),
                    () -> revertir(v),
                    () -> revertir(v),
                    () -> revertir(otroReverso)));
            Collections.shuffle(llegadas, new java.util.Random(semilla));
            llegadas.forEach(l -> {
                try {
                    l.call();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            quedaComoSiNada(c);
        }
    }

    @Test
    @DisplayName("rechaza el recargo en otra moneda aunque su reverso ya haya llegado: no mueve nada")
    void otraMoneda() {
        var c = caso(Moneda.USD);
        revertir(c.reverso());
        assertThatThrownBy(() -> anotar(c.recargo())).hasMessageContaining("tipo de cambio");
        assertThat((BigDecimal) dslFixtura.fetchValue(
                        "SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id = ?", c.fondo()))
                .isEqualByComparingTo("200.00");
    }

    @Test
    @DisplayName(
            "fuera de orden: con el grupo todavia sin fondo, el recargo espera; al reprocesarlo encuentra su reverso")
    void grupoSinFondoTodavia() {
        var escenario = fixtura.escenario(fixtura.usuario());
        var recargo = new AporteAplicado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                escenario.grupoId(),
                Dinero.de("25.00", Moneda.BOB),
                "FONDO_GARANTIA");
        var reverso = reversoDe(recargo.transaccionId());
        assertThatThrownBy(() -> anotar(recargo)).isInstanceOf(IllegalStateException.class);
        revertir(reverso);
        UUID fondo = fixtura.fondo(escenario.grupoId(), "200.00");

        anotar(recargo);

        quedaComoSiNada(new Caso(escenario.grupoId(), fondo, recargo, reverso));
    }

    private int guardados(UUID original) {
        return ((Number) dslFixtura.fetchValue(
                        "SELECT count(*) FROM garantia.reverso_sin_recargo WHERE transaccion_original_id = ?",
                        original))
                .intValue();
    }

    @Test
    @DisplayName(
            "fuera de orden: el reverso que podria ser de un recargo queda guardado una vez; el que no puede serlo, no")
    void soloSeGuardaLoQuePodriaSerDelFondo() {
        UUID original = UUID.randomUUID();
        var deAporte = reversoDe(original);
        assertThat(revertir(deAporte)).isEqualTo(Resultado.EN_ESPERA);
        assertThat(revertir(deAporte)).isEqualTo(Resultado.EN_ESPERA);
        assertThat(guardados(original)).isEqualTo(1);

        UUID ajena = UUID.randomUUID();
        var deRecarga = new TransaccionReversada(
                UUID.randomUUID(), UUID.randomUUID(), ajena, UUID.randomUUID(), Optional.of("RECARGA"));
        assertThat(revertir(deRecarga)).isEqualTo(Resultado.NO_ES_DEL_FONDO);
        assertThat(guardados(ajena)).isZero();
    }

    @Test
    @DisplayName("fuera de orden: un reverso que no dice de que era la original se guarda igual, no se pierde")
    void sinOrigenNoSeDescarta() {
        var c = caso();
        var sinOrigen = new TransaccionReversada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.recargo().transaccionId(),
                c.reverso().transaccionReversoId(),
                Optional.empty());
        assertThat(revertir(sinOrigen)).isEqualTo(Resultado.EN_ESPERA);
        assertThat(anotar(c.recargo())).isEqualTo(Resultado.ANOTADO_Y_REVERTIDO);
        quedaComoSiNada(c);
    }

    @Test
    @DisplayName(
            "rechaza: R-GAR-19, el rol del servicio no edita ni borra lo guardado, y una persona no lo ve ni lo crea")
    void constanciaSellada() {
        UUID original = UUID.randomUUID();
        revertir(reversoDe(original));
        var servicio = DSL.using(new TransactionAwareDataSourceProxy(SERVICIO), SQLDialect.POSTGRES);
        var datos = new Datos(servicio);
        for (String sentencia : List.of(
                "UPDATE garantia.reverso_sin_recargo SET recibido_en = now() WHERE transaccion_original_id = ?",
                "DELETE FROM garantia.reverso_sin_recargo WHERE transaccion_original_id = ?")) {
            assertThatThrownBy(() -> COMO_SERVICIO.execute(t -> servicio.execute(sentencia, original)))
                    .hasStackTraceContaining("permission denied");
        }
        var persona = contextoDe(UUID.randomUUID());
        Integer vistas = COMO_SERVICIO.execute(t -> datos.conContexto(persona, dsl -> dsl.fetch(
                        "SELECT 1 FROM garantia.reverso_sin_recargo WHERE transaccion_original_id = ?", original)
                .size()));
        assertThat(vistas).isZero();
        assertThatThrownBy(() -> COMO_SERVICIO.execute(t -> datos.conContexto(persona, dsl -> {
                    new FondoRepositorio()
                            .guardarReversoSinRecargo(
                                    dsl,
                                    UUID.randomUUID(),
                                    UUID.randomUUID(),
                                    UUID.randomUUID(),
                                    java.time.OffsetDateTime.now());
                    return null;
                })))
                .hasStackTraceContaining("row-level security");
        assertThat(guardados(original)).isEqualTo(1);
    }
}
