package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.tarifas.aplicacion.ConsultarTarifarioVigente;
import bo.aportaya.tarifas.infraestructura.TarifarioRepositorio;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-093 · el tarifario vigente lo consulta cualquier persona con sesion, con {@code svc_tarifas}. */
class TarifarioVigenteRolRealRepositorioTest extends BaseDeTarifas {

    @Test
    @DisplayName("rls · una persona ve el tarifario vigente por su codigo; un codigo que no existe sale vacio")
    void vigentePorCodigo() {
        String codigo = "TAR-" + UUID.randomUUID().toString().substring(0, 8);
        UUID tarifario = fixtura.tarifarioVigente(codigo);
        fixtura.activar(tarifario);
        var consulta = new ConsultarTarifarioVigente(new Datos(dsl), new TarifarioRepositorio(), Reloj.delSistema());
        var persona = contextoDe(fixtura.usuario());

        Optional<UUID> propio = transaccion.execute(t -> consulta.ejecutar(codigo, persona));
        Optional<UUID> inexistente = transaccion.execute(t -> consulta.ejecutar("NO-EXISTE-" + codigo, persona));

        assertThat(propio).contains(tarifario);
        assertThat(inexistente).isEmpty();
    }
}
