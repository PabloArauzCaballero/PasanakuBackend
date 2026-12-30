package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaApelacion;
import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaResolucionDeApelacion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.infraestructura.LecturaDeExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-GAR-32 · lo anulado sale de las colas y su descargo o apelación ya no se resuelven. */
class CU25AnulacionEnColasTest extends BaseDeAnulacion {

    @Test
    @DisplayName(
            "Dado un descargo presentado sobre un expediente con anulacion propuesta · Cuando otra persona confirma la anulacion · Entonces sale de las colas y el descargo ya no se puede resolver")
    void colas() {
        Caso c = sinAviso();
        registrar(aviso(c, Tipo.DESCARGO_HABILITADO, ahora()));
        transaccion.execute(t -> expedienteSinAvisoCU.presentarDescargo(
                new EntradaDescargo(c.expedienteId(), "No corresponde", "[]"), c.suyo()));
        ContextoSesion primera = operador();
        ContextoSesion segunda = operador();
        UUID propuesta = proponer(c, primera).propuesta().propuestaId();

        var cola = transaccion.execute(t -> anulacion.pendientes(1, 100, primera, IP));
        assertThat(cola.items())
                .filteredOn(i -> i.expedienteId().equals(c.expedienteId()))
                .singleElement()
                .satisfies(i -> assertThat(i.esMia()).isTrue());
        assertThat(cola.total()).isPositive();
        assertThat(enCola(c, segunda)).isTrue();

        confirmar(c, propuesta, segunda);

        assertThat(enCola(c, segunda)).isFalse();
        assertThatThrownBy(() -> transaccion.execute(t -> expedienteSinAvisoCU.resolverDescargo(
                        new EntradaResolucion(c.expedienteId(), false, "Tarde"), operador())))
                .hasMessageContaining("cerrado");
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.descargo_participante WHERE registro_id = ? AND estado = 'PRESENTADO'",
                        c.expedienteId()))
                .isEqualTo(1);
        java.util.List<LecturaDeExpedientes.DescargoPendiente> quedan = transaccion.execute(t ->
                new Datos(dsl).conContexto(segunda, d -> new LecturaDeExpedientes().descargosPendientes(d, 100, 0)));
        assertThat(quedan).noneMatch(x -> x.expedienteId().equals(c.expedienteId()));
    }

    @Test
    @DisplayName(
            "Dada una apelacion abierta · Cuando dos personas anulan el expediente · Entonces la sancion queda revocada y la apelacion no se puede resolver")
    void conApelacion() {
        Caso c = sinAviso();
        transaccion.execute(t -> expedienteSinAvisoCU.presentarDescargo(
                new EntradaDescargo(c.expedienteId(), "No corresponde", "[]"), c.suyo()));
        transaccion.execute(t -> expedienteSinAvisoCU.resolverDescargo(
                new EntradaResolucion(c.expedienteId(), false, "No alcanza"), operador()));
        transaccion.execute(t -> apelacionCU.apelar(new EntradaApelacion(c.expedienteId(), "Falta algo"), c.suyo()));

        confirmar(c, proponer(c, operador()).propuesta().propuestaId(), operador());

        assertThat(dslFixtura
                        .fetchOne("SELECT estado FROM garantia.sancion WHERE registro_id = ?", c.expedienteId())
                        .get(0, String.class))
                .isEqualTo("REVOCADA");
        assertThatThrownBy(() -> transaccion.execute(t -> apelacionCU.resolver(
                        new EntradaResolucionDeApelacion(c.expedienteId(), false, "Firme"), operador())))
                .hasMessageContaining("cerrado");
    }

    private boolean enCola(Caso c, ContextoSesion quien) {
        return transaccion.execute(t -> anulacion.pendientes(1, 100, quien, IP)).items().stream()
                .anyMatch(i -> i.expedienteId().equals(c.expedienteId()));
    }
}
