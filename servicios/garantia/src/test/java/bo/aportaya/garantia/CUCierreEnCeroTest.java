package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.CierreDelFondoDelModeloA;
import bo.aportaya.garantia.aplicacion.CierreDelFondoDelModeloA.Resultado;
import bo.aportaya.garantia.infraestructura.CierreDelFondoRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Modelo A · un fondo que nunca recibio nada no se queda reintentando. El mayor es un doble. Datos sinteticos. */
class CUCierreEnCeroTest extends BaseDeCobertura {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @Test
    @DisplayName("limite: un fondo sin aportes ni deudas cierra en cero, una sola vez")
    void vacio() {
        UUID grupo = fixtura.escenario(fixtura.usuario()).grupoId();
        UUID fondo = fixtura.fondo(grupo, "0.00");
        var cierre = new CierreDelFondoDelModeloA(
                new Datos(dsl),
                transaccion,
                new FondoRepositorio(),
                new DeudaRepositorio(),
                new CierreDelFondoRepositorio(),
                (g, moneda) -> Optional.of(Dinero.de("0.00", Moneda.BOB)),
                (g, participantes) -> Optional.of(java.util.Map.of()),
                titulares,
                new Outbox("garantia"),
                Reloj.delSistema());

        assertThat(cierre.cerrar(grupo, UUID.randomUUID()).resultado()).isEqualTo(Resultado.CERRADO);
        assertThat(cierre.cerrar(grupo, UUID.randomUUID()).resultado()).isEqualTo(Resultado.YA_CERRADO);
        assertThat(dslFixtura
                        .fetchOne("SELECT estado FROM garantia.fondo_garantia WHERE id = ?", fondo)
                        .get(0, String.class))
                .isEqualTo("CERRADO");
    }
}
