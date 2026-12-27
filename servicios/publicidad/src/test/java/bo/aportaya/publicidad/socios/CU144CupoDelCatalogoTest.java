package bo.aportaya.publicidad.socios;

import static bo.aportaya.plataforma.dominio.ArchivoPorLeer.de;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.CupoDeMemoria;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 127 · una carga de catalogo reserva por lo que ocupa descomprimida, no por lo que pesa el ZIP. */
class CU144CupoDelCatalogoTest extends BaseDeSocios {

    @Test
    @DisplayName(
            "concurrencia: con otra subida en curso, un ZIP de pocos KB igual espera su lugar, y al liberarse entra")
    void zipChico() {
        UUID socio = socioNuevo();
        UUID admin = vinculado(socio, "ADMIN");
        var leidos = new AtomicInteger();
        var zip = new bo.aportaya.plataforma.dominio.ArchivoPorLeer(200, () -> {
            leidos.incrementAndGet();
            return CU144CargarCatalogoTest.tresImagenes();
        });
        String clave = UUID.randomUUID().toString();
        CupoDeMemoria.DE_SUBIDAS.con(1, () -> assertThatThrownBy(() ->
                        cu144.cargar(socio, de(CU144CargarCatalogoTest.tresFilas()), zip, clave, portal(admin), false))
                .isInstanceOf(ServicioNoDisponible.class));
        assertThat(leidos).as("lo que no tiene lugar no se lee").hasValue(0);
        var cargada = cu144.cargar(socio, de(CU144CargarCatalogoTest.tresFilas()), zip, clave, portal(admin), false);
        assertThat(cargada.cabecera().estado()).isEqualTo("LISTA");
    }
}
