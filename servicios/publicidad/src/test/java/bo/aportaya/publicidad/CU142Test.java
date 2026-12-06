package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio.SugerenciaVista;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-142 · Sugerir al socio (MKT Ola 1, lote L2) contra PostgreSQL real: la compra que habilita la elige la escritura
 * (R-PUB-11), la clave hace idempotente el envio y el socio las lee una vez. Rechazos en {@link CU142RechazosTest}.
 * Datos SINTETICOS.
 */
class CU142Test extends FixturaDeResenas {

    @Test
    @DisplayName(
            "Dada una persona con una compra PAGADA del socio · Cuando le sugiere un producto con 5 estrellas dos veces con la misma clave · Entonces queda una sola sugerencia RECIBIDA")
    void mismaClaveUnaSolaSugerencia() {
        compra(comprador, "PAGADA");
        String clave = clave();
        var entrada = sugerencia("Traigan café molido en bolsa de medio kilo");
        SugerenciaVista primera = cu142.sugerir(socio, clave, entrada, contextoDe(comprador));
        SugerenciaVista segunda = cu142.sugerir(socio, clave, entrada, contextoDe(comprador));

        assertThat(segunda.sugerenciaId()).isEqualTo(primera.sugerenciaId());
        assertThat(sugerenciasDe(comprador)).isEqualTo(1);
        assertThat(primera.estado()).isEqualTo("RECIBIDA");
        assertThat(primera.tipo()).isEqualTo("PRODUCTO");
        assertThat(primera.estrellas()).isEqualTo(5);
        assertThat(primera.textoFiltrado()).isFalse();
    }

    @Test
    @DisplayName(
            "cuadre: la sugerencia queda atada a la compra entregada más reciente de la persona con ese socio, y su texto sale filtrado")
    void eligeLaUltimaEntregada() {
        compra(comprador, "ENTREGA_CONFIRMADA");
        UUID masReciente = compra(comprador, "PAGADA");
        compra(comprador, "RETENIDA");
        UUID[] otro = otroSocio();
        compraDe(comprador, otro[0], otro[1], "PAGADA");

        SugerenciaVista s =
                cu142.sugerir(socio, clave(), sugerencia("Escribime a cliente@ejemplo.bo"), contextoDe(comprador));

        UUID atada = dslFixtura
                .fetchOne("SELECT compra_a_aliado_id FROM publicidad.sugerencia_socio WHERE id = ?", s.sugerenciaId())
                .get(0, UUID.class);
        assertThat(atada).isEqualTo(masReciente);
        assertThat(s.texto()).isEqualTo("Escribime a ***");
        assertThat(s.textoFiltrado()).isTrue();
    }

    @Test
    @DisplayName(
            "Dado un representante activo del socio con dos sugerencias RECIBIDA · Cuando las lista dos veces y después las marca leídas dos veces · Entonces el listado no cambia su estado, la primera marca devuelve 2 y la segunda 0")
    void leerYMarcar() {
        UUID ana = fixtura.usuario();
        compra(ana, "PAGADA");
        compra(comprador, "PAGADA");
        SugerenciaVista deAna = cu142.sugerir(socio, clave(), sugerencia("Más variedad"), contextoDe(ana));
        SugerenciaVista mia = cu142.sugerir(socio, clave(), sugerencia("Envío los sábados"), contextoDe(comprador));

        var primera = cu142.delSocio(socio, null, null, contextoDe(representante));
        var segunda = cu142.delSocio(socio, null, null, contextoDe(representante));
        assertThat(primera.items()).hasSize(2).allMatch(x -> "RECIBIDA".equals(x.estado()));
        assertThat(segunda.items()).allMatch(x -> "RECIBIDA".equals(x.estado()));

        var ids = List.of(deAna.sugerenciaId(), mia.sugerenciaId());
        assertThat(cu142.marcarLeidas(socio, ids, contextoDe(representante))).isEqualTo(2);
        assertThat(cu142.marcarLeidas(socio, ids, contextoDe(representante))).isZero();
        assertThat(cu142.delSocio(socio, null, null, contextoDe(representante)).items())
                .allMatch(x -> "LEIDA".equals(x.estado()));
        assertThat(cu142.mias(null, null, contextoDe(ana)).items())
                .extracting(SugerenciaVista::sugerenciaId)
                .containsExactly(deAna.sugerenciaId());
    }

    @Test
    @DisplayName(
            "cuadre: una sugerencia OCULTA (moderación) no le sale al socio y su autor la sigue viendo en «Mis sugerencias»")
    void ocultaNoLeSaleAlSocio() {
        compra(comprador, "PAGADA");
        SugerenciaVista visible = cu142.sugerir(socio, clave(), sugerencia("Visible"), contextoDe(comprador));
        SugerenciaVista oculta = cu142.sugerir(socio, clave(), sugerencia("Oculta"), contextoDe(comprador));
        // Lo que hara la bandeja de moderacion (Ola 2): sacarla del socio. Por SQL desde la fixtura.
        dslFixtura.execute(
                "UPDATE publicidad.sugerencia_socio SET estado = 'OCULTA' WHERE id = ?", oculta.sugerenciaId());

        assertThat(cu142.delSocio(socio, null, null, contextoDe(representante)).items())
                .extracting(SugerenciaVista::sugerenciaId)
                .containsExactly(visible.sugerenciaId());
        assertThat(cu142.mias(null, null, contextoDe(comprador)).items())
                .extracting(SugerenciaVista::sugerenciaId)
                .containsExactlyInAnyOrder(visible.sugerenciaId(), oculta.sugerenciaId());
    }

    @Test
    @DisplayName(
            "cuadre: marcar leídas solo cambia las RECIBIDA de ese socio; ids ajenos, inexistentes o de otro socio no cambian y no son error")
    void marcarSoloLasDelSocio() {
        compra(comprador, "PAGADA");
        UUID[] otro = otroSocio();
        compraDe(comprador, otro[0], otro[1], "PAGADA");
        SugerenciaVista propia = cu142.sugerir(socio, clave(), sugerencia("Una"), contextoDe(comprador));
        SugerenciaVista ajena = cu142.sugerir(otro[0], clave(), sugerencia("Otra"), contextoDe(comprador));

        int marcadas = cu142.marcarLeidas(
                socio,
                List.of(propia.sugerenciaId(), ajena.sugerenciaId(), UUID.randomUUID()),
                contextoDe(representante));

        assertThat(marcadas).isEqualTo(1);
        assertThat(cu142.mias(null, null, contextoDe(comprador)).items())
                .filteredOn(x -> x.sugerenciaId().equals(ajena.sugerenciaId()))
                .singleElement()
                .satisfies(x -> assertThat(x.estado()).isEqualTo("RECIBIDA"));
    }

    @Test
    @DisplayName("cuadre: las páginas de sugerencias no repiten ni pierden filas al seguir el cursor")
    void paginas() {
        compra(comprador, "PAGADA");
        List<UUID> enviadas = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            enviadas.add(cu142.sugerir(socio, clave(), sugerencia("Idea " + i), contextoDe(comprador))
                    .sugerenciaId());
        }
        List<UUID> delSocio = new ArrayList<>();
        List<UUID> mias = new ArrayList<>();
        String cursorSocio = null;
        String cursorMias = null;
        do {
            var p = cu142.delSocio(socio, 2, cursorSocio, contextoDe(representante));
            p.items().forEach(x -> delSocio.add(x.sugerenciaId()));
            cursorSocio = p.proximoCursor().orElse(null);
        } while (cursorSocio != null);
        do {
            var p = cu142.mias(2, cursorMias, contextoDe(comprador));
            p.items().forEach(x -> mias.add(x.sugerenciaId()));
            cursorMias = p.proximoCursor().orElse(null);
        } while (cursorMias != null);

        assertThat(delSocio).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(enviadas);
        assertThat(mias).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(enviadas);
    }
}
