package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.DeclararConLaObligacionDeSuDueno;
import bo.aportaya.garantia.aplicacion.DeclararConLaObligacionDeSuDueno.Declaracion;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora.Lectura;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora.Resultado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * dec9 lote5 (H3.S1.M1) · declarar un incumplimiento con el saldo y los dias de mora que afirma {@code aportes}, no el
 * cliente. El expediente se abre contra la base real; {@code aportes} es un DOBLE declarado del contrato
 * {@link ObligacionesEnMora} (regla 65). Tres niveles: correcto (el expediente guarda las cifras del dueno, no las del
 * cliente), limite (la misma declaracion dos veces abre un solo expediente) e invalido
 * (obligacion inexistente, de otro participante o de otro grupo; el dueno no contesta). La cuota sin vencer o sin saldo
 * esta en {@link CU25DeclararCuotaExigibleTest}: hasta el 2026-12-25 el saldo cero figuraba aca como caso valido, sin nada
 * en CU-25 que lo respaldara (la precondicion 1 pide una obligacion vencida e impaga).
 */
class CU25DeclararConLaObligacionDeSuDuenoTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private DeclararConLaObligacionDeSuDueno con(ObligacionesEnMora dueno) {
        var proveedor = new StaticListableBeanFactory();
        proveedor.addBean("duenos", dueno);
        return new DeclararConLaObligacionDeSuDueno(
                expedienteCU,
                proveedor.getBeanProvider(ObligacionesEnMora.class),
                RELOJ,
                new bo.aportaya.garantia.aplicacion.ExpedienteDeLaCuota(
                        new bo.aportaya.plataforma.datos.Datos(dsl),
                        new bo.aportaya.garantia.infraestructura.ExpedienteRepositorio()));
    }

    private static Declaracion declaracion(
            FixturaDeGarantia.Escenario e, UUID usuario, String codigo, UUID participante) {
        return new Declaracion(
                codigo,
                usuario,
                participante,
                e.grupoId(),
                e.periodoId(),
                e.cupoId(),
                e.obligacionId(),
                "APORTE_IMPAGO",
                "GRAVE",
                "AUTOMATICO_VENCIMIENTO",
                false,
                "LOG_SISTEMA",
                "Tres recordatorios acusados, sin pago",
                null,
                null);
    }

    private static Lectura lectura(FixturaDeGarantia.Escenario e, String saldo, int dias) {
        return new Lectura(
                e.obligacionId(),
                e.grupoId(),
                e.periodoId(),
                e.cupoId(),
                e.participanteId(),
                Dinero.de(saldo, Moneda.BOB),
                dias,
                RELOJ.hoy().minusDays(1),
                false);
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    @DisplayName("cuadre (correcto) · el expediente guarda el saldo y los dias de mora del dueno de la obligacion")
    void cifrasDelDueno() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        var servicio = con(id -> Resultado.de(lectura(e, "790.00", 7)));

        var salida = transaccion.execute(t -> servicio.declarar(
                declaracion(e, usuario, "EXP-" + corto(), e.participanteId()),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));

        assertThat(salida.esNuevo()).isTrue();
        var fila = dslFixtura.fetchOne(
                "SELECT monto_involucrado, dias_mora_al_detectar FROM garantia.registro_incumplimiento WHERE id = ?",
                salida.expedienteId());
        assertThat(fila.get("monto_involucrado", java.math.BigDecimal.class)).isEqualByComparingTo("790.00");
        assertThat(fila.get("dias_mora_al_detectar", Integer.class)).isEqualTo(7);
    }

    @Test
    @DisplayName(
            "reintento (limite) · la misma declaracion dos veces abre un solo expediente, y devuelve ese aunque se haya pagado en el medio")
    void reintento() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        AtomicInteger consultas = new AtomicInteger();
        var servicio = con(id -> {
            consultas.incrementAndGet();
            return Resultado.de(lectura(e, consultas.get() == 1 ? "120.00" : "0.00", 1));
        });
        var pedido = declaracion(e, usuario, "EXP-" + corto(), e.participanteId());

        var primera = transaccion.execute(
                t -> servicio.declarar(pedido, ComoElServicio.operador(contextoDe(fixtura.usuario()))));
        var segunda = transaccion.execute(
                t -> servicio.declarar(pedido, ComoElServicio.operador(contextoDe(fixtura.usuario()))));

        assertThat(primera.esNuevo()).isTrue();
        assertThat(segunda.esNuevo()).isFalse();
        assertThat(segunda.expedienteId()).isEqualTo(primera.expedienteId());
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                        e.obligacionId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza (invalido) · una obligacion inexistente, de otro participante o de otro grupo: AP-CU25-11 y nada se escribe")
    void rechazaObligacionAjena() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        var inexistente = con(id -> Resultado.noExiste());
        var deOtroParticipante = con(id -> Resultado.de(new Lectura(
                e.obligacionId(),
                e.grupoId(),
                e.periodoId(),
                e.cupoId(),
                UUID.randomUUID(),
                Dinero.de("1.00", Moneda.BOB),
                1,
                RELOJ.hoy().minusDays(1),
                false)));
        var deOtroGrupo = con(id -> Resultado.de(new Lectura(
                e.obligacionId(),
                UUID.randomUUID(),
                e.periodoId(),
                e.cupoId(),
                e.participanteId(),
                Dinero.de("1.00", Moneda.BOB),
                1,
                RELOJ.hoy().minusDays(1),
                false)));

        for (var servicio : new DeclararConLaObligacionDeSuDueno[] {inexistente, deOtroParticipante, deOtroGrupo}) {
            assertThatThrownBy(() -> transaccion.execute(t -> servicio.declarar(
                            declaracion(e, usuario, "EXP-" + corto(), e.participanteId()),
                            ComoElServicio.operador(contextoDe(fixtura.usuario())))))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("no existe para ese participante");
        }
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                        e.obligacionId()))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza (limite) · si aportes no contesta (sin respuesta o el puerto falla) es 503 AP-CU25-12 y no se abre nada")
    void rechazaDuenoCaido() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        ObligacionesEnMora sinRespuesta = id -> Resultado.sinRespuesta();
        ObligacionesEnMora rompe = id -> {
            throw new IllegalStateException("aportes caido");
        };

        for (var dueno : new ObligacionesEnMora[] {sinRespuesta, rompe}) {
            var servicio = con(dueno);
            assertThatThrownBy(() -> transaccion.execute(t -> servicio.declarar(
                            declaracion(e, usuario, "EXP-" + corto(), e.participanteId()),
                            ComoElServicio.operador(contextoDe(fixtura.usuario())))))
                    .isInstanceOf(ServicioNoDisponible.class);
        }
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                        e.obligacionId()))
                .isZero();
    }
}
