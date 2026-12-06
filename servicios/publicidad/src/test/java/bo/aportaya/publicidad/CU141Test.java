package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.EntradaResena;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.ResenaVista;
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio.AutoresPublicos;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.CompraPropia;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Conflicto;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-141 · Calificar y resenar una compra (MKT Ola 1, lote L2: H1.S4.M3, M4, M5 y M6) contra PostgreSQL real. Los
 * rechazos viven en {@link CU141RechazosTest}. Datos SINTETICOS; los telefonos no pertenecen a nadie.
 */
class CU141Test extends FixturaDeResenas {

    @Test
    @DisplayName(
            "Dada una compra PAGADA de la persona · Cuando la califica con 5 y 4 estrellas dos veces con la misma clave · Entonces queda una sola reseña PUBLICADA")
    void mismaClaveUnaSolaResena() {
        UUID compra = compra(comprador, "PAGADA");
        String clave = clave();
        var entrada = new EntradaResena(5, 4, "Muy rico, llegó a tiempo");
        ResenaVista primera = cu141.calificar(compra, clave, entrada, contextoDe(comprador));
        ResenaVista segunda = cu141.calificar(compra, clave, entrada, contextoDe(comprador));

        assertThat(segunda.resenaId()).isEqualTo(primera.resenaId());
        assertThat(resenasDeLaCompra(compra)).isEqualTo(1);
        assertThat(estadoDeResena(primera.resenaId())).isEqualTo("PUBLICADA");
        assertThat(primera.estrellasProducto()).isEqualTo(5);
        assertThat(primera.estrellasSocio()).isEqualTo(4);
        assertThat(primera.publicacionId()).as("copiado de la compra").isEqualTo(oferta);
        assertThat(primera.socioId()).as("copiado de la compra").isEqualTo(socio);
        assertThat(primera.textoFiltrado()).isFalse();
    }

    @Test
    @DisplayName(
            "Dada una reseña cuyo texto incluye un número de teléfono · Cuando se publica · Entonces el teléfono aparece enmascarado y textoFiltrado es verdadero")
    void telefonoEnmascarado() {
        UUID compra = compra(comprador, "ENTREGA_CONFIRMADA");
        ResenaVista r = calificar(compra, comprador, 4, 4, "Buen producto, escribime al 71234567");

        assertThat(r.texto()).contains("Buen producto, escribime al ***");
        assertThat(r.textoFiltrado()).isTrue();
        String guardado = dslFixtura
                .fetchOne("SELECT texto FROM publicidad.resena_compra WHERE id = ?", r.resenaId())
                .get(0, String.class);
        assertThat(guardado).as("el original no se guarda").doesNotContain("71234567");
    }

    @Test
    @DisplayName(
            "Dada una reseña publicada · Cuando una persona la denuncia dos veces · Entonces hay una sola denuncia ABIERTA, la reseña sigue PUBLICADA y la segunda recibe 409 AP-CU141-05")
    void denunciaDosVeces() {
        ResenaVista r = calificar(compra(comprador, "PAGADA"), comprador, 2, 2, "No me gustó");
        UUID vecino = fixtura.usuario();

        var d = cu141.denunciar(r.resenaId(), clave(), "OFENSIVA", null, contextoDe(vecino));
        assertThatThrownBy(() -> cu141.denunciar(r.resenaId(), clave(), "FALSA", null, contextoDe(vecino)))
                .isInstanceOf(Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-05"));

        assertThat(d.estado()).isEqualTo("ABIERTA");
        assertThat(denunciasDe(r.resenaId())).isEqualTo(1);
        assertThat(estadoDeResena(r.resenaId())).isEqualTo("PUBLICADA");
        var tienda = cu141.deLaPublicacion(oferta, null, null, contextoDe(vecino));
        assertThat(tienda.pagina().items())
                .as("A11: la denunciada sigue en la tienda hasta que moderación resuelve")
                .anyMatch(x -> x.resenaId().equals(r.resenaId()));
        assertThat(tienda.resumen().cantidad()).as("y sigue en el promedio").isEqualTo(1);
    }

    @Test
    @DisplayName(
            "reintento: la misma clave de denuncia devuelve la misma denuncia y no crea otra fila (clave guardada, 1.4.0)")
    void denunciaRepetidaConLaMismaClave() {
        ResenaVista r = calificar(compra(comprador, "PAGADA"), comprador, 3, 3, null);
        UUID vecino = fixtura.usuario();
        String clave = clave();
        var primera = cu141.denunciar(r.resenaId(), clave, "SPAM", "parece copiada", contextoDe(vecino));
        var segunda = cu141.denunciar(r.resenaId(), clave, "SPAM", "parece copiada", contextoDe(vecino));
        var conDatos =
                cu141.denunciar(r.resenaId(), clave(), "OTRO", "llamame al 71234567", contextoDe(fixtura.usuario()));

        assertThat(segunda.denunciaId()).isEqualTo(primera.denunciaId());
        assertThat(denunciasDe(r.resenaId())).isEqualTo(2);
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.denuncia_resena WHERE id = ?::uuid AND detalle LIKE '%71234567%'",
                        conDatos.denunciaId()))
                .as("el detalle se guarda filtrado")
                .isZero();
    }

    @Test
    @DisplayName(
            "reintento: el representante ACTIVO responde una vez; la misma clave devuelve la misma respuesta y otra clave recibe 409 AP-CU141-04")
    void responderUnaVez() {
        ResenaVista r = calificar(compra(comprador, "PAGADA"), comprador, 4, 5, "Bien");
        String clave = clave();
        var respondida = cu141.responder(r.resenaId(), clave, "¡Gracias por tu compra!", contextoDe(representante));
        var repetida = cu141.responder(r.resenaId(), clave, "¡Gracias por tu compra!", contextoDe(representante));

        assertThat(respondida.respuestaSocio()).contains("¡Gracias por tu compra!");
        assertThat(respondida.respondidaEn()).isPresent();
        assertThat(repetida.respondidaEn()).isEqualTo(respondida.respondidaEn());
        assertThat(contar("SELECT count(*) FROM publicidad.resena_compra WHERE clave_respuesta = ?", clave))
                .isEqualTo(1);
        assertThatThrownBy(() ->
                        cu141.responder(r.resenaId(), clave(), "¡Gracias por tu compra!", contextoDe(representante)))
                .isInstanceOf(Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-04"));
    }

    @Test
    @DisplayName(
            "cuadre: el resumen de la publicación y el del socio cuentan solo las PUBLICADAS y coinciden con las reseñas (H1.S4.M5)")
    void agregados() {
        UUID ana = fixtura.usuario();
        UUID luis = fixtura.usuario();
        UUID eva = fixtura.usuario();
        calificar(compra(ana, "PAGADA"), ana, 5, 3, "Excelente");
        calificar(compra(luis, "ENTREGA_CONFIRMADA"), luis, 4, 5, null);
        ResenaVista enRevision = calificar(compra(eva, "PAGADA"), eva, 1, 1, "Malo");
        moderar(enRevision.resenaId(), "EN_REVISION");

        var dePublicacion = cu141.deLaPublicacion(oferta, null, null, contextoDe(comprador));
        assertThat(dePublicacion.pagina().items()).hasSize(2);
        assertThat(dePublicacion.resumen().cantidad()).isEqualTo(2);
        assertThat(dePublicacion.resumen().promedio()).contains("4.5");
        assertThat(dePublicacion.resumen().cinco()).isEqualTo(1);
        assertThat(dePublicacion.resumen().cuatro()).isEqualTo(1);
        assertThat(dePublicacion.resumen().uno()).as("la EN_REVISION no suma").isZero();

        var delSocio = cu141.delSocio(socio, null, null, contextoDe(comprador));
        assertThat(delSocio.resumen().cantidad()).isEqualTo(2);
        assertThat(delSocio.resumen().promedio()).contains("4.0");
        assertThat(delSocio.resumen().tres()).isEqualTo(1);
        assertThat(delSocio.resumen().cinco()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "cuadre: el autor sale siempre como «Comprador verificado» en reseñas y sugerencias, nunca su nombre ni su id (A10)")
    void autorPublico() {
        UUID ana = fixtura.usuario();
        ResenaVista r = calificar(compra(ana, "PAGADA"), ana, 5, 5, null);
        var s = cu142.sugerir(socio, clave(), sugerencia("Más variedad"), contextoDe(ana));

        assertThat(r.autor()).isEqualTo(AutoresPublicos.COMPRADOR_VERIFICADO).doesNotContain(ana.toString());
        assertThat(s.autor()).isEqualTo(AutoresPublicos.COMPRADOR_VERIFICADO);
        assertThat(cu141.delSocio(socio, null, null, contextoDe(comprador))
                        .pagina()
                        .items())
                .allMatch(x -> AutoresPublicos.COMPRADOR_VERIFICADO.equals(x.autor()));
    }

    @Test
    @DisplayName("cuadre: la página de reseñas no repite ni pierde filas al seguir el cursor")
    void paginaDeResenas() {
        List<UUID> esperadas = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            UUID quien = fixtura.usuario();
            esperadas.add(calificar(compra(quien, "PAGADA"), quien, 4, 4, null).resenaId());
        }
        List<UUID> vistas = new ArrayList<>();
        String cursor = null;
        do {
            var p = cu141.delSocio(socio, 2, cursor, contextoDe(comprador)).pagina();
            p.items().forEach(r -> vistas.add(r.resenaId()));
            cursor = p.proximoCursor().orElse(null);
        } while (cursor != null);

        assertThat(vistas).hasSize(5).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(esperadas);
    }

    @Test
    @DisplayName(
            "cuadre: «Mis compras» trae solo las compras de la persona, de la más nueva a la más vieja, con puedeCalificar y resenaId correctos (H1.S4.M6)")
    void misCompras() {
        UUID retenida = compra(comprador, "RETENIDA");
        UUID pagada = compra(comprador, "PAGADA");
        UUID calificada = compra(comprador, "ENTREGA_CONFIRMADA");
        UUID liberada = compra(comprador, "LIBERADA");
        UUID ajena = compra(fixtura.usuario(), "PAGADA");
        UUID resena = calificar(calificada, comprador, 5, 5, null).resenaId();

        var p1 = misCompras.listar(2, null, contextoDe(comprador));
        var p2 = misCompras.listar(2, p1.proximoCursor().orElseThrow(), contextoDe(comprador));

        assertThat(p1.items()).extracting(CompraPropia::compraId).containsExactly(liberada, calificada);
        assertThat(p2.items()).extracting(CompraPropia::compraId).containsExactly(pagada, retenida);
        assertThat(p2.proximoCursor()).isEmpty();
        assertThat(p1.items()).extracting(CompraPropia::puedeCalificar).containsExactly(false, false);
        assertThat(p1.items().get(1).resenaId()).contains(resena);
        assertThat(p2.items()).extracting(CompraPropia::puedeCalificar).containsExactly(true, false);
        assertThat(p1.items().get(0).monto()).isEqualByComparingTo("120.00");
        assertThat(p1.items().get(0).nombreDelSocio()).isNotBlank();
        assertThat(misCompras.listar(null, null, contextoDe(comprador)).items())
                .extracting(CompraPropia::compraId)
                .doesNotContain(ajena);
    }

    @Test
    @DisplayName(
            "concurrencia: dos calificarCompra en paralelo con claves distintas sobre la misma compra dejan una sola reseña; la otra recibe 409 AP-CU141-02 (la UNIQUE de R-PUB-10 decide)")
    void dosCalificacionesSimultaneas() throws Exception {
        UUID compra = compra(comprador, "PAGADA");
        var largada = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(2);
        try {
            Callable<Object> intento = () -> {
                largada.await();
                try {
                    return cu141.calificar(compra, clave(), new EntradaResena(5, 5, null), contextoDe(comprador));
                } catch (Conflicto e) {
                    return e;
                }
            };
            Future<Object> a = hilos.submit(intento);
            Future<Object> b = hilos.submit(intento);
            largada.countDown();
            List<Object> resultados = List.of(obtener(a), obtener(b));

            assertThat(resultados).filteredOn(ResenaVista.class::isInstance).hasSize(1);
            assertThat(resultados)
                    .filteredOn(Conflicto.class::isInstance)
                    .singleElement()
                    .satisfies(e -> assertThat(codigo((Conflicto) e)).isEqualTo("AP-CU141-02"));
            assertThat(resenasDeLaCompra(compra)).isEqualTo(1);
        } finally {
            hilos.shutdownNow();
        }
    }

    private static Object obtener(Future<Object> f) throws InterruptedException, ExecutionException {
        return f.get();
    }
}
