package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.garantia.aplicacion.AporteAlFondoDelModeloA;
import bo.aportaya.garantia.aplicacion.PedirElAporteAlFondo;
import bo.aportaya.garantia.aplicacion.PedirElAporteAlFondo.Cupo;
import bo.aportaya.garantia.aplicacion.PedirElAporteAlFondo.Periodo;
import bo.aportaya.garantia.dominio.puertos.NivelDelParticipante;
import bo.aportaya.garantia.infraestructura.AporteDelFondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** Modelo A · al abrir un periodo se pide el aporte al fondo de cada cupo. El nivel es un doble; datos sinteticos. */
class CUPedirElAporteAlFondoTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private PedirElAporteAlFondo servicio() {
        NivelDelParticipante nivel = (usuario, instante) -> Optional.of("NIVEL-INICIAL");
        @SuppressWarnings("unchecked")
        ObjectProvider<NivelDelParticipante> niveles = mock(ObjectProvider.class);
        when(niveles.getIfAvailable()).thenReturn(nivel);
        return new PedirElAporteAlFondo(
                new Datos(dsl),
                new AporteAlFondoDelModeloA(
                        ParametrosSinteticos.parametros(), (grupo, moneda) -> Optional.of(Dinero.cero(moneda))),
                new AporteDelFondoRepositorio(),
                niveles,
                new Outbox("garantia"),
                Reloj.delSistema());
    }

    @Test
    @DisplayName(
            "correcto: cada cupo recibe un pedido por el porcentaje de su nivel, y repetir el aviso no pide de nuevo")
    void pide() {
        UUID grupo = UUID.randomUUID();
        var periodo = new Periodo(
                UUID.randomUUID(),
                UUID.randomUUID(),
                grupo,
                UUID.randomUUID(),
                LocalDate.now().plusDays(10),
                LocalDate.now().plusDays(15),
                OffsetDateTime.now(),
                List.of(new Cupo(
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), Dinero.de("500.00", Moneda.BOB))));

        assertThat((int) transaccion.execute(t -> servicio().pedir(periodo))).isEqualTo(1);
        assertThat((int) transaccion.execute(t -> servicio().pedir(periodo))).isZero();

        assertThat(dslFixtura
                        .fetch(
                                "SELECT payload ->> 'monto' FROM garantia.evento_dominio WHERE tipo = ? AND payload ->> 'grupoId' = ?",
                                PedirElAporteAlFondo.CALCULADO,
                                grupo.toString())
                        .getValues(0, String.class))
                .containsExactly("10.00");
    }
}
