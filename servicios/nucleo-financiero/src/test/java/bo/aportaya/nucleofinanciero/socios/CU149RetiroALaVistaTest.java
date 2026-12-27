package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.EnCaminoAlBanco;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetirosPendientes;
import bo.aportaya.nucleofinanciero.infraestructura.RetirosPendientesRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 133 · el retiro de un negocio que quedo esperando se ve en la lista de Tesoreria, y deja de verse al pagarse. */
class CU149RetiroALaVistaTest extends BaseDeRetiroDeSocio {

    /** La espera de esa orden: la base la comparten otras pruebas, que dejan sus propios retiros. */
    private List<ConsultarRetirosPendientes.Espera> espera(UUID orden) {
        return espera(orden, sistema);
    }

    private List<ConsultarRetirosPendientes.Espera> espera(UUID orden, ContextoSesion quien) {
        var consulta = new ConsultarRetirosPendientes(
                new Datos(dsl),
                new RetirosPendientesRepositorio(),
                Reloj.delSistema(),
                new BanderaDeRetirosDeSocio(true));
        return transaccion
                .execute(t -> consulta.listar(100, Optional.empty(), Optional.empty(), quien))
                .items()
                .stream()
                .filter(e -> e.retiro().ordenId().equals(orden))
                .toList();
    }

    @Test
    @DisplayName("cuadre: el retiro de un negocio aparece mientras espera, como de NEGOCIO y por su neto; pagado, no")
    void elDeUnNegocio() {
        cuentaLista();
        UUID orden = retirar("300.00", UUID.randomUUID().toString()).salida().ordenRetiroId();

        assertThat(espera(orden)).singleElement().satisfies(e -> {
            assertThat(e.retiro().deNegocio()).isTrue();
            assertThat(e.retiro().estado()).isEqualTo("AUTORIZADA");
            assertThat(e.retiro().neto().monto()).isEqualByComparingTo("300.00");
            assertThat(e.horas()).isZero();
        });

        EnCaminoAlBanco.dejar(dslFixtura, orden);
        assertThat(espera(orden))
                .singleElement()
                .satisfies(e -> assertThat(e.retiro().estado()).isEqualTo("EN_PROCESO"));
        transaccion.execute(t -> retiroCU.confirmarPago(orden, sistema));
        assertThat(espera(orden)).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un retiro de negocio con la primera firma puesta · Cuando lo consulta quien la puso y después otra persona de Tesorería · Entonces solo quien firmó ve la propuesta como propia")
    void propuestaPropia() {
        cuentaLista();
        UUID orden = retirar("300.00", UUID.randomUUID().toString()).salida().ordenRetiroId();
        UUID ana = usuario();
        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_retiro SET liberacion_propuesta_por = ?, liberacion_propuesta_en = now() WHERE id = ?",
                ana,
                orden);

        var deAna =
                ContextoSesion.de(ana, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        var deOtro = ContextoSesion.de(
                usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));

        assertThat(espera(orden, deAna)).singleElement().satisfies(e -> assertThat(e.propuestaPropia())
                .isTrue());
        assertThat(espera(orden, deOtro)).singleElement().satisfies(e -> assertThat(e.propuestaPropia())
                .isFalse());
    }
}
