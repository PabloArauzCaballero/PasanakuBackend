package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.aplicacion.CU07FotoDePerfil;
import bo.aportaya.identidad.aplicacion.FotoDePerfilEnLaCuenta;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.AmbitoArchivo;
import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.io.ByteArrayInputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 127 · CU-07: la foto de perfil mira el peso antes de leer. Dobles declarados: el almacen y la base. */
class CU07PesoAntesDeLeerTest {

    private static final int TOPE = (int) AmbitoArchivo.PERFIL.tamanoMaximo();

    private final AlmacenDeArchivos almacen = mock(AlmacenDeArchivos.class);
    private final FotoDePerfilEnLaCuenta base = mock(FotoDePerfilEnLaCuenta.class);

    @Test
    @DisplayName("rechaza un byte pasado del tope, o un archivo vacio, sin leer ni tocar el almacen ni la base")
    void pasadoDePeso() {
        for (int bytes : new int[] {TOPE + 1, 0}) {
            var flujo = new ByteArrayInputStream(new byte[TOPE + 1]);
            assertThatThrownBy(() -> subir(flujo, bytes)).isInstanceOf(ErrorDeDominio.class);
            assertThat(flujo.available()).isEqualTo(TOPE + 1);
        }
        verifyNoInteractions(almacen, base);
    }

    @Test
    @DisplayName("limite: justo en el tope llega al almacen")
    void justoEnElTope() {
        when(almacen.guardar(any(), any(), any()))
                .thenReturn(
                        new ArchivoGuardado(ClaveObjeto.de("s3://prueba/foto.jpg"), "a".repeat(64), "image/jpeg", 1));
        var flujo = new ByteArrayInputStream(new byte[1]);
        assertThatCode(() -> subir(flujo, TOPE)).doesNotThrowAnyException();
        verify(almacen).guardar(any(), any(), any());
    }

    private void subir(ByteArrayInputStream flujo, long bytes) {
        new CU07FotoDePerfil(almacen, base)
                .cambiar(
                        bo.aportaya.plataforma.dominio.ContextoSesion.de(
                                java.util.UUID.randomUUID(),
                                "PARTICIPANTE",
                                new bo.aportaya.plataforma.dominio.Traza("prueba")),
                        flujo,
                        bytes,
                        "foto.jpg");
    }
}
