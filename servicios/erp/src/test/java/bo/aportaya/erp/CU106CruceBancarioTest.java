package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CruceConElBanco;
import bo.aportaya.erp.dominio.ExtractoDeBanco;
import bo.aportaya.erp.infraestructura.ExtractosDeEmpresaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-CTB-62 · el extracto entra una vez y el cruce no escribe; sin el mayor no propone. */
class CU106CruceBancarioTest extends BaseDeErp {

    private CruceConElBanco cruce() {
        // El doble del libro no sabe del banco: es el caso «no se pudo leer el mayor».
        return new CruceConElBanco(new Datos(dsl), new ExtractosDeEmpresaRepositorio(), libro, 3, 2000);
    }

    private static String archivo() {
        return ExtractoDeBanco.CABECERA + "\n2026-12-10;"
                + UUID.randomUUID().toString().substring(0, 8) + ";Alquiler;;100.00";
    }

    @Test
    @DisplayName("rechaza el mismo archivo cargado dos veces")
    void unaSolaVez() {
        var quien = contextoDe(fixtura.usuario());
        var contenido = archivo();
        var cargado = transaccion.execute(t -> cruce().cargar("BOB", contenido, quien));

        assertThatThrownBy(() -> transaccion.execute(t -> cruce().cargar("BOB", contenido, quien)))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(contar(
                        "SELECT count(*) FROM erp.linea_de_extracto_de_empresa WHERE extracto_de_empresa_id = ?::uuid",
                        cargado.extractoId()))
                .isEqualTo(1);
        assertThat(rechazaLaBase("DELETE FROM erp.extracto_de_empresa WHERE id = ?::uuid", cargado.extractoId()))
                .isNotBlank();
    }

    @Test
    @DisplayName("rechaza proponer un cruce sin el mayor del banco")
    void sinMayor() {
        var quien = contextoDe(fixtura.usuario());
        var cargado = transaccion.execute(t -> cruce().cargar("BOB", archivo(), quien));

        var cargados = transaccion.execute(t -> cruce().cargados(quien));
        assertThat(cargados).isNotEmpty();
        assertThatThrownBy(() -> transaccion.execute(t -> cruce().cruce(cargado.extractoId(), quien)))
                .isInstanceOf(ServicioNoDisponible.class);
    }
}
