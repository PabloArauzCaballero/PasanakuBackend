package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.EntradaBloque;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.Hecho;
import bo.aportaya.transparencia.aplicacion.ListarBloques;
import bo.aportaya.transparencia.infraestructura.CadenaRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-093 · los eslabones publicos de un grupo con {@code svc_transparencia}: los suyos, y vacio si no sello nada. */
class CU72BloquesPublicosRolRealTest extends BaseDeTransparencia {

    /** La ruta es publica: el controlador la atiende como proceso del sistema. */
    private static final ContextoSesion PUBLICO = ContextoSesion.deSistema(
            UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));

    @Test
    @DisplayName("rls: cualquiera lee los bloques sellados de un grupo; uno que no sello nada da una lista vacia")
    void bloquesDeUnGrupo() {
        UUID grupo = fixtura.grupo();
        UUID joven = fixtura.grupo();
        OffsetDateTime hasta = OffsetDateTime.now(ZoneOffset.UTC);
        var hecho = new Hecho(
                "PAGO", UUID.randomUUID(), Map.of("monto", "500.00", "concepto", "Sintetico"), hasta.minusDays(1));
        var sellado = transaccion.execute(t -> bloqueCU.sellar(
                new EntradaBloque(grupo, "CIERRE_PERIODO", List.of(hecho), hasta.minusDays(30), hasta, 0), PUBLICO));
        var bloques = new ListarBloques(new Datos(dsl), new CadenaRepositorio());

        List<ListarBloques.Bloque> delGrupo = transaccion.execute(t -> bloques.ejecutar(grupo, PUBLICO));
        List<ListarBloques.Bloque> delJoven = transaccion.execute(t -> bloques.ejecutar(joven, PUBLICO));

        assertThat(delGrupo).singleElement().satisfies(b -> {
            assertThat(b.hash()).isEqualTo(sellado.hashBloque());
            assertThat(b.cantidadEventos()).isEqualTo(1);
        });
        assertThat(delJoven).isEmpty();
    }
}
