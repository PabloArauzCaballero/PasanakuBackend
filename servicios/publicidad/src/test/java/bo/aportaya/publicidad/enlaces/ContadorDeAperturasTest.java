package bo.aportaya.publicidad.enlaces;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.publicidad.enlaces.aplicacion.ContadorDeAperturas;
import bo.aportaya.publicidad.enlaces.dominio.Apertura;
import bo.aportaya.publicidad.enlaces.infraestructura.AperturaRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.TransaccionDeSocios;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** CU-187 · con el contador caido, abrir un enlace no falla. La base es un doble declarado que responde con error. */
class ContadorDeAperturasTest {

    @Test
    void cu187_si_la_base_falla_al_contar_quien_abre_no_se_entera() {
        TransaccionDeSocios caida = mock(TransaccionDeSocios.class);
        when(caida.en(any(), any())).thenThrow(new IllegalStateException("base caida"));
        var contador = new ContadorDeAperturas(caida, new AperturaRepositorio(), Reloj.delSistema(), Runnable::run);

        assertThatCode(() -> contador.contar(
                        new Apertura(Apertura.ENLACE, UUID.randomUUID(), Apertura.CLIC, false),
                        new Traza(UUID.randomUUID().toString())))
                .doesNotThrowAnyException();
        verify(caida).en(any(), any());
    }
}
