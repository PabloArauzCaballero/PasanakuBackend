package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU14RechazarReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad;
import bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ReversaDirecta;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SolicitudReversoRepositorio;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios;
import bo.aportaya.nucleofinanciero.socios.dominio.VinculosDelNegocio.Vinculo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-BIL-65: quien firmo el permiso sigue sin parte en el negocio cuando se lo gasta. */
class CU14FirmantesDelPermisoTest extends BaseDePermisoDeDevolucion {

    @Test
    @DisplayName(
            "Dado un permiso aprobado · Cuando una de las dos personas que firmaron pasa a tener parte en el negocio · Entonces no se lo puede gastar y queda sin usar")
    void firmanteConParte() {
        UUID solicitud = devolucionPedida();
        frenar();
        permisos(true).pedir(solicitud, MOTIVO, cumple1);
        permisos(true).aprobar(solicitud, cumple2);
        permisos(true).exigirFirmasAjenas(solicitud, autoriza);

        vinculo.set(Vinculo.PARTE);
        rechaza(() -> permisos(true).exigirFirmasAjenas(solicitud, autoriza), "AP-CU14-17");
        vinculo.set(Vinculo.NO_SE_SABE);
        assertThatThrownBy(() -> permisos(true).exigirFirmasAjenas(solicitud, autoriza))
                .isInstanceOf(ServicioNoDisponible.class);
    }

    /** El camino de la autorizacion por la web: la comprobacion de afuera y recien despues el segundo acto. */
    private void autorizarComoLaWeb(UUID solicitud) {
        var cu = reverso(true);
        var interes = new InteresEnLaBilletera(
                cu,
                new CU14RechazarReverso(
                        new Datos(dsl),
                        new SolicitudReversoRepositorio(),
                        new ReversoRepositorio(),
                        Reloj.delSistema()),
                org.mockito.Mockito.mock(ReversaDirecta.class),
                org.mockito.Mockito.mock(CU17BloquearPorAutoridad.class),
                (negocio, persona) -> new RepresentacionDeSocios.NoRepresenta(),
                (grupo, persona) -> java.util.Optional.of(false),
                frenos(),
                permisos(true));
        transaccion.execute(t -> {
            var pedida = cu.verSolicitud(solicitud, autoriza);
            var ajenos = interes.antesDeAutorizar(
                    solicitud, pedida.transaccionOriginalId(), pedida.solicitadaPor(), autoriza);
            return cu.autorizar(solicitud, ajenos, autoriza);
        });
    }

    @Test
    @DisplayName(
            "Dado un permiso aprobado y un firmante que pasó a tener parte · Cuando se autoriza el reverso · Entonces responde AP-CU14-17, no se mueve plata y el permiso queda sin usar")
    void autorizarConFirmanteConParte() {
        UUID solicitud = devolucionPedida();
        frenar();
        permisos(true).pedir(solicitud, MOTIVO, cumple1);
        permisos(true).aprobar(solicitud, cumple2);
        var saldo = saldoDelLibro(cuentaDelSocio);
        int movimientos = movimientos();

        vinculo.set(Vinculo.PARTE);
        rechaza(() -> autorizarComoLaWeb(solicitud), "AP-CU14-17");

        assertThat(movimientos()).isEqualTo(movimientos);
        assertThat(saldoDelLibro(cuentaDelSocio)).isEqualByComparingTo(saldo);
        vinculo.set(Vinculo.AJENA);
        autorizarComoLaWeb(solicitud);
        assertThat(movimientos()).isGreaterThan(movimientos);
    }
}
