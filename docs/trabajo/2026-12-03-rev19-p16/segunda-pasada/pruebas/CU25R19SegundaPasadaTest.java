package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** REV-19 segunda pasada: fallo inyectado DESPUES de abrir el expediente automatico. Postgres real, svc_garantia. */
class CU25R19SegundaPasadaTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @Test
    @DisplayName(
            "REV19b · si falla despues de declarar, no queda ni expediente ni marca de evento; el reintento del mismo event_id abre UNO")
    void falloDespuesDeDeclarar() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        UUID evento = UUID.randomUUID();
        var cuota = new CuotaEnMora(
                evento,
                UUID.randomUUID(),
                e.obligacionId(),
                e.grupoId(),
                e.periodoId(),
                e.cupoId(),
                e.participanteId(),
                Dinero.de("500.00", Moneda.BOB),
                1);
        var rompe =
                new CU25DeclararIncumplimiento(
                        new Datos(dsl),
                        new ExpedienteRepositorio(),
                        new Outbox("garantia"),
                        Reloj.delSistema(),
                        PLAZO_DE_DESCARGO) {
                    @Override
                    public SalidaDeclaracion declarar(EntradaDeclaracion entrada, ContextoSesion ctx) {
                        var s = super.declarar(entrada, ctx);
                        assertThat(s.esNuevo()).isTrue();
                        throw new IllegalStateException("fallo inyectado por REV-19b despues de declarar");
                    }
                };
        assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_garantia");
                    return new ExpedientePorCuotaEnMora(
                                    p -> Optional.of(usuario),
                                    new AperturaAutomaticaDelExpediente(new Datos(dsl), rompe))
                            .procesar(cuota);
                }))
                .hasMessageContaining("fallo inyectado");
        String marcas = "SELECT count(*)::int FROM garantia.evento_consumido WHERE id_evento = ?";
        String exp = "SELECT count(*)::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?";
        assertThat(contar(marcas, evento)).isZero();
        assertThat(contar(exp, e.obligacionId())).isZero();
        var r = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return new ExpedientePorCuotaEnMora(
                            p -> Optional.of(usuario),
                            new AperturaAutomaticaDelExpediente(new Datos(dsl), expedienteCU))
                    .procesar(cuota);
        });
        assertThat(r).isEqualTo(Resultado.ABIERTO);
        assertThat(contar(marcas, evento)).isEqualTo(1);
        assertThat(contar(exp, e.obligacionId())).isEqualTo(1);
        System.out.println("REV19b GARANTIA-FALLO | tras fallo: 0 marcas, 0 expedientes | reintento: " + r
                + ", 1 marca, 1 expediente");
    }
}
