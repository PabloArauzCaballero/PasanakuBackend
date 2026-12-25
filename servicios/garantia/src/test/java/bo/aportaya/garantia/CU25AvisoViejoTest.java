package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-25 · Condicion 124: garantia puede leer un aviso de mora de hace dias. Pregunta cuanto se debe hoy antes de acusar a
 * nadie. PostgreSQL real con el rol del servicio; aportes es un doble de su puerto (regla 65).
 */
class CU25AvisoViejoTest extends BaseDeGarantia {

    private record Caso(UUID usuario, FixturaDeGarantia.Escenario escenario) {}

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    /** Aportes confirma lo mismo que dice el aviso. */
    static ObligacionesEnMora seDebe(CuotaEnMora c) {
        return debiendo(c, c.montoPendiente());
    }

    private static ObligacionesEnMora debiendo(CuotaEnMora c, Dinero saldo) {
        return id -> ObligacionesEnMora.Resultado.de(new ObligacionesEnMora.Lectura(
                id, c.grupoId(), c.periodoId(), c.cupoId(), c.participanteId(), saldo, c.diasMora()));
    }

    private Caso caso() {
        UUID usuario = fixtura.usuario();
        return new Caso(usuario, fixtura.escenario(usuario));
    }

    private static CuotaEnMora cuota(Caso c, UUID eventoId) {
        var e = c.escenario();
        return new CuotaEnMora(
                eventoId,
                UUID.randomUUID(),
                e.obligacionId(),
                e.grupoId(),
                e.periodoId(),
                e.cupoId(),
                e.participanteId(),
                Dinero.de("500.00", Moneda.BOB),
                1);
    }

    private Resultado procesar(CuotaEnMora cuota, Caso c, ObligacionesEnMora aportes) {
        var apertura = new AperturaAutomaticaDelExpediente(new Datos(dsl), expedienteCU);
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return new ExpedientePorCuotaEnMora(p -> Optional.of(c.usuario()), aportes, apertura).procesar(cuota);
        });
    }

    private int expedientes(UUID obligacionId) {
        return contar(
                "SELECT count(*)::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?", obligacionId);
    }

    private int avisos(UUID usuario) {
        return contar(
                "SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.incumplimiento_declarado' AND payload->>'usuarioId' = ?",
                usuario.toString());
    }

    @Test
    @DisplayName("rechaza abrir un expediente por una cuota que ya se pagó: el aviso era viejo, y nadie queda acusado")
    void yaSePago() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());

        assertThat(procesar(cuota, c, debiendo(cuota, Dinero.cero(Moneda.BOB)))).isEqualTo(Resultado.YA_NO_SE_DEBE);
        assertThat(procesar(cuota, c, id -> ObligacionesEnMora.Resultado.noExiste()))
                .isEqualTo(Resultado.YA_NO_SE_DEBE);

        assertThat(expedientes(cuota.obligacionId())).isZero();
        assertThat(avisos(c.usuario())).isZero();
    }

    @Test
    @DisplayName("reintento: si aportes no contesta no se abre nada; cuando contesta, se abre por lo que falta hoy")
    void aportesNoContesta() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());

        assertThatThrownBy(() -> procesar(cuota, c, id -> ObligacionesEnMora.Resultado.sinRespuesta()))
                .isInstanceOf(ExpedientePorCuotaEnMora.DeudaSinConfirmar.class);
        assertThat(expedientes(cuota.obligacionId())).isZero();

        assertThat(procesar(cuota, c, debiendo(cuota, Dinero.de("120.00", Moneda.BOB))))
                .isEqualTo(Resultado.ABIERTO);
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT monto_involucrado::text FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                                cuota.obligacionId())
                        .get(0, String.class))
                .isEqualTo("120.00");
    }
}
