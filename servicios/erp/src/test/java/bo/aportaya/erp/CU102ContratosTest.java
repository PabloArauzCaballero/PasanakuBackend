package bo.aportaya.erp;

import static bo.aportaya.erp.dominio.VigenciaDeContrato.POR_VENCER;
import static bo.aportaya.erp.dominio.VigenciaDeContrato.REEMPLAZADO;
import static bo.aportaya.erp.dominio.VigenciaDeContrato.VENCIDO;
import static bo.aportaya.erp.dominio.VigenciaDeContrato.VIGENTE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.ContratosConProveedores;
import bo.aportaya.erp.dominio.AltaDeContrato;
import bo.aportaya.erp.dominio.VigenciaDeContrato;
import bo.aportaya.erp.infraestructura.ContratosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-CTB-64 · contratos: el aviso de vencimiento y el reemplazo. */
class CU102ContratosTest extends BaseDeErp {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 20);

    private ContratosConProveedores contratos() {
        return contratosHasta(500);
    }

    private ContratosConProveedores contratosHasta(int maximo) {
        return new ContratosConProveedores(
                new Datos(dsl),
                new ContratosRepositorio(),
                Reloj.fijo(Instant.parse("2026-12-20T12:00:00Z")),
                30,
                maximo);
    }

    private UUID registrar(UUID tercero, String numero, LocalDate fin, UUID reemplaza, ContextoSesion quien) {
        var alta = new AltaDeContrato(tercero, numero, "Hosting", HOY.minusYears(1), fin, null, null, reemplaza);
        return transaccion.execute(t -> contratos().registrar(alta, quien));
    }

    private VigenciaDeContrato situacionDe(UUID id, ContextoSesion quien) {
        return transaccion.execute(t -> contratos().lista(quien)).items().stream()
                .filter(c -> c.contrato().id().equals(id))
                .findFirst()
                .orElseThrow()
                .situacion();
    }

    @Test
    @DisplayName("cuadre · vencido, por vencer en el borde de los días, vigente y reemplazado")
    void vigencias() {
        var quien = contextoDe(fixtura.usuario());
        var tercero =
                fixtura.tercero("PROVEEDOR", "C-" + UUID.randomUUID().toString().substring(0, 8));
        var vencido = registrar(tercero, "V-1", HOY.minusDays(1), null, quien);
        var borde = registrar(tercero, "B-1", HOY.plusDays(30), null, quien);
        var lejos = registrar(tercero, "L-1", HOY.plusDays(31), null, quien);

        assertThat(situacionDe(vencido, quien)).isEqualTo(VENCIDO);
        assertThat(situacionDe(borde, quien)).isEqualTo(POR_VENCER);
        assertThat(situacionDe(lejos, quien)).isEqualTo(VIGENTE);

        registrar(tercero, "V-2", HOY.plusYears(1), vencido, quien);
        assertThat(situacionDe(vencido, quien)).isEqualTo(REEMPLAZADO);
    }

    @Test
    @DisplayName("rechaza número repetido, fechas al revés o un tercero que no es proveedor")
    void rechazos() {
        var quien = contextoDe(fixtura.usuario());
        var tercero =
                fixtura.tercero("PROVEEDOR", "C-" + UUID.randomUUID().toString().substring(0, 8));
        registrar(tercero, "R-1", HOY, null, quien);

        assertThatThrownBy(() -> registrar(tercero, "R-1", HOY, null, quien)).isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(() -> registrar(tercero, "R-2", HOY.minusYears(2), null, quien))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(() -> registrar(UUID.randomUUID(), "R-3", HOY, null, quien))
                .isInstanceOf(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName("cuadre · pasado el tope, la lista avisa que está cortada")
    void listaCortada() {
        var quien = contextoDe(fixtura.usuario());
        var tercero =
                fixtura.tercero("PROVEEDOR", "C-" + UUID.randomUUID().toString().substring(0, 8));
        for (int i = 0; i < 3; i++) {
            registrar(tercero, "T-" + i, HOY.plusYears(20), null, quien);
        }

        var lista = transaccion.execute(t -> contratosHasta(2).lista(quien));

        assertThat(lista.truncado()).isTrue();
        assertThat(lista.items()).hasSize(2);
    }
}
