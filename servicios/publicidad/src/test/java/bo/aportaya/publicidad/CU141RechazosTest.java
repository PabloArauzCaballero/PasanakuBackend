package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.EntradaResena;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.ResenaVista;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Conflicto;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.CursorInvalido;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.RechazosDeLaBase;
import bo.aportaya.publicidad.infraestructura.ResenaDeCompraRepositorio;
import bo.aportaya.publicidad.infraestructura.ResenaDeCompraRepositorio.NuevaResena;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-141 · lo que se rechaza (MKT Ola 1, lote L2), contra PostgreSQL real: la elegibilidad en la escritura (R-PUB-10),
 * BOLA (404 sin contar por que), las claves de otra operacion y lo que la base rechaza aunque alguien se saltee la
 * aplicacion. Datos SINTETICOS.
 */
class CU141RechazosTest extends FixturaDeResenas {

    @Test
    @DisplayName(
            "Dada una compra RETENIDA de la persona · Cuando intenta calificarla · Entonces recibe 409 AP-CU141-01 y no se crea nada")
    void compraRetenida() {
        UUID compra = compra(comprador, "RETENIDA");
        assertThatThrownBy(() -> calificar(compra, comprador, 5, 5, null))
                .isInstanceOf(Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-01"));
        assertThat(resenasDeLaCompra(compra)).isZero();
    }

    @Test
    @DisplayName(
            "Dada una compra de otra persona · Cuando alguien ajeno intenta calificarla · Entonces recibe 404 y no se crea nada")
    void compraAjena() {
        UUID compra = compra(fixtura.usuario(), "PAGADA");
        assertThatThrownBy(() -> calificar(compra, comprador, 5, 5, null)).isInstanceOf(NoEncontrado.class);
        assertThatThrownBy(() -> calificar(UUID.randomUUID(), comprador, 5, 5, null))
                .as("la que no existe responde igual que la ajena")
                .isInstanceOf(NoEncontrado.class);
        assertThat(resenasDeLaCompra(compra)).isZero();
    }

    @Test
    @DisplayName(
            "rechaza las compras que no se entregaron (LIBERADA, RECHAZADA, PAGO_FALLIDO, PENDIENTE_RETENCION) con AP-CU141-01: los estados de R-PUB-08 que no cuentan")
    void estadosNoEntregados() {
        for (String estado : List.of("LIBERADA", "RECHAZADA", "PAGO_FALLIDO", "PENDIENTE_RETENCION")) {
            UUID compra = compra(comprador, estado);
            assertThatThrownBy(() -> calificar(compra, comprador, 3, 3, null))
                    .as(estado)
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-01"));
            assertThat(resenasDeLaCompra(compra)).isZero();
        }
    }

    @Test
    @DisplayName(
            "rechaza calificar otra vez la misma compra con otra clave (AP-CU141-02, R-PUB-10): una compra, una reseña")
    void segundaResena() {
        UUID compra = compra(comprador, "PAGADA");
        calificar(compra, comprador, 5, 5, null);
        assertThatThrownBy(() -> calificar(compra, comprador, 1, 1, "Cambié de opinión"))
                .isInstanceOf(Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-02"));
        assertThat(resenasDeLaCompra(compra)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza una clave que ya identifica otra reseña, una denuncia o una sugerencia (AP-CU141-06)")
    void claveDeOtraOperacion() {
        String clave = clave();
        UUID primera = compra(comprador, "PAGADA");
        UUID segunda = compra(comprador, "PAGADA");
        ResenaVista r = cu141.calificar(primera, clave, new EntradaResena(4, 4, null), contextoDe(comprador));
        assertThatThrownBy(() -> cu141.calificar(segunda, clave, new EntradaResena(4, 4, null), contextoDe(comprador)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-06"));

        UUID vecino = fixtura.usuario();
        String deDenuncia = clave();
        cu141.denunciar(r.resenaId(), deDenuncia, "OTRO", null, contextoDe(vecino));
        assertThatThrownBy(() ->
                        cu141.calificar(segunda, deDenuncia, new EntradaResena(4, 4, null), contextoDe(comprador)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-06"));
        assertThatThrownBy(() -> cu141.responder(r.resenaId(), clave, "Gracias", contextoDe(representante)))
                .as("la clave de la reseña no sirve para responderla")
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-06"));
        assertThatThrownBy(() -> cu141.denunciar(r.resenaId(), clave, "OTRO", null, contextoDe(vecino)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-06"));
        String deRespuesta = clave();
        cu141.responder(r.resenaId(), deRespuesta, "Gracias", contextoDe(representante));
        assertThatThrownBy(() ->
                        cu141.calificar(segunda, deRespuesta, new EntradaResena(4, 4, null), contextoDe(comprador)))
                .as("la clave de una respuesta no sirve para calificar")
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-06"));
        assertThat(resenasDeLaCompra(segunda)).isZero();
    }

    @Test
    @DisplayName(
            "rechaza la clave de la denuncia de A reenviada por B sobre la misma reseña (AP-CU141-06): B no ve la denuncia de A y sigue habiendo una sola")
    void claveDeLaDenunciaDeOtraPersona() {
        ResenaVista r = calificar(compra(comprador, "PAGADA"), comprador, 2, 2, null);
        UUID a = fixtura.usuario();
        UUID b = fixtura.usuario();
        String k = clave();
        var deA = cu141.denunciar(r.resenaId(), k, "SPAM", null, contextoDe(a));
        assertThatThrownBy(() -> cu141.denunciar(r.resenaId(), k, "SPAM", null, contextoDe(b)))
                .as("quién denunció es privado: la clave de A no le devuelve a B la denuncia de A")
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-06"));
        assertThat(denunciasDe(r.resenaId())).isEqualTo(1);
        assertThat(cu141.denunciar(r.resenaId(), k, "SPAM", null, contextoDe(a)).denunciaId())
                .as("A con su propia clave recibe su misma denuncia")
                .isEqualTo(deA.denunciaId());
    }

    @Test
    @DisplayName("rechaza un texto que solo trae datos personales o groserías (AP-CU141-03) y no crea nada")
    void textoNoPublicable() {
        UUID compra = compra(comprador, "PAGADA");
        assertThatThrownBy(() -> calificar(compra, comprador, 5, 5, "71234567 carajo"))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-03"));
        assertThat(resenasDeLaCompra(compra)).isZero();
        ResenaVista r = calificar(compra, comprador, 5, 5, "   ");
        assertThat(r.texto()).as("en blanco es sin texto, no un error").isEmpty();
    }

    @Test
    @DisplayName("rechaza que el autor denuncie su propia reseña (AP-CU141-07) y no la saca de la tienda")
    void denunciarLaPropia() {
        ResenaVista r = calificar(compra(comprador, "PAGADA"), comprador, 5, 5, null);
        assertThatThrownBy(() -> cu141.denunciar(r.resenaId(), clave(), "OTRO", null, contextoDe(comprador)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-07"));
        assertThat(estadoDeResena(r.resenaId())).isEqualTo("PUBLICADA");
        assertThat(denunciasDe(r.resenaId())).isZero();
    }

    @Test
    @DisplayName("rechaza denunciar una reseña que no existe o que moderación ya sacó de la tienda (404)")
    void denunciarInvisible() {
        ResenaVista r = calificar(compra(comprador, "PAGADA"), comprador, 2, 2, null);
        moderar(r.resenaId(), "EN_REVISION");
        UUID otro = fixtura.usuario();
        assertThatThrownBy(() -> cu141.denunciar(r.resenaId(), clave(), "OFENSIVA", null, contextoDe(otro)))
                .as("EN_REVISION ya no está visible")
                .isInstanceOf(NoEncontrado.class);
        assertThatThrownBy(() -> cu141.denunciar(UUID.randomUUID(), clave(), "OFENSIVA", null, contextoDe(otro)))
                .isInstanceOf(NoEncontrado.class);
        assertThat(denunciasDe(r.resenaId())).isZero();
    }

    @Test
    @DisplayName(
            "Dada una reseña publicada de un socio · Cuando un representante activo de ese socio la denuncia · Entonces recibe 422 AP-CU141-08, no se crea denuncia y la reseña sigue PUBLICADA")
    void elSocioNoDenunciaLasSuyas() {
        ResenaVista r = calificar(compra(comprador, "PAGADA"), comprador, 1, 1, "Malo");
        assertThatThrownBy(() -> cu141.denunciar(r.resenaId(), clave(), "FALSA", null, contextoDe(representante)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-08"));
        assertThat(denunciasDe(r.resenaId())).isZero();
        assertThat(estadoDeResena(r.resenaId())).isEqualTo("PUBLICADA");
        UUID revocado = fixtura.usuario();
        representar(socio, revocado, "REVOCADO");
        cu141.denunciar(r.resenaId(), clave(), "FALSA", null, contextoDe(revocado));
        assertThat(denunciasDe(r.resenaId()))
                .as("un representante REVOCADO ya no es el socio")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza responder a quien no es representante ACTIVO del socio de la reseña (404, BOLA)")
    void responderSinRepresentar() {
        ResenaVista r = calificar(compra(comprador, "PAGADA"), comprador, 4, 4, null);
        UUID revocado = fixtura.usuario();
        representar(socio, revocado, "REVOCADO");
        UUID deOtroSocio = otroSocio()[2];
        for (UUID quien : List.of(comprador, revocado, deOtroSocio, fixtura.usuario())) {
            assertThatThrownBy(() -> cu141.responder(r.resenaId(), clave(), "Gracias", contextoDe(quien)))
                    .isInstanceOf(NoEncontrado.class);
        }
        assertThatThrownBy(() -> cu141.responder(UUID.randomUUID(), clave(), "Gracias", contextoDe(representante)))
                .isInstanceOf(NoEncontrado.class);
        assertThatThrownBy(() -> cu141.responder(r.resenaId(), clave(), "71234567", contextoDe(representante)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-03"));
    }

    @Test
    @DisplayName(
            "rechaza listar reseñas de una publicación que no está a la venta o de un socio que no está ACTIVO (404)")
    void listarInvisible() {
        UUID suspendido = fixtura.socio("SUSPENDIDO");
        assertThatThrownBy(() -> cu141.deLaPublicacion(UUID.randomUUID(), null, null, contextoDe(comprador)))
                .isInstanceOf(NoEncontrado.class);
        assertThatThrownBy(() -> cu141.delSocio(suspendido, null, null, contextoDe(comprador)))
                .isInstanceOf(NoEncontrado.class);
        assertThatThrownBy(() -> cu141.delSocio(UUID.randomUUID(), null, null, contextoDe(comprador)))
                .isInstanceOf(NoEncontrado.class);
    }

    @Test
    @DisplayName("rechaza un cursor mal formado o emitido por otra lista (AP-CU140-05)")
    void cursorAjeno() {
        for (int i = 0; i < 3; i++) {
            compra(comprador, "PAGADA");
        }
        String deMisCompras = misCompras
                .listar(1, null, contextoDe(comprador))
                .proximoCursor()
                .orElseThrow();
        assertThatThrownBy(() -> cu141.delSocio(socio, 1, deMisCompras, contextoDe(comprador)))
                .isInstanceOf(CursorInvalido.class);
        for (String roto : List.of("no-es-base64!", "YQ", "bWlzLWNvbXByYXN8eHx5")) {
            assertThatThrownBy(() -> misCompras.listar(1, roto, contextoDe(comprador)))
                    .as(roto)
                    .isInstanceOf(CursorInvalido.class);
        }
    }

    @Test
    @DisplayName(
            "rechaza en la base una reseña de una compra RETENIDA aunque se saltee la aplicación (R-PUB-10) y la traduce a 409 AP-CU141-01, nunca a un 500")
    void laBaseExigeLaElegibilidad() {
        UUID compra = compra(comprador, "RETENIDA");
        RuntimeException crudo = insertarResenaDirecto(compra, comprador, clave());
        assertThat(raizDe(crudo)).contains("R-PUB-10");
        assertThat(RechazosDeLaBase.traducir(crudo))
                .isInstanceOf(Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-01"));
    }

    @Test
    @DisplayName(
            "rechaza en la base la segunda reseña de una compra y la segunda denuncia de una persona (UNIQUE de R-PUB-10) con 409 AP-CU141-02 y AP-CU141-05")
    void laBaseExigeLaUnicidad() {
        UUID compra = compra(comprador, "PAGADA");
        ResenaVista r = calificar(compra, comprador, 5, 5, null);
        RuntimeException segunda = insertarResenaDirecto(compra, comprador, clave());
        assertThat(codigo(RechazosDeLaBase.traducir(segunda))).isEqualTo("AP-CU141-02");

        UUID vecino = fixtura.usuario();
        cu141.denunciar(r.resenaId(), clave(), "SPAM", null, contextoDe(vecino));
        RuntimeException otraDenuncia = capturar(
                """
                INSERT INTO publicidad.denuncia_resena
                    (id, resena_compra_id, denunciada_por, motivo, estado, clave_idempotencia, creada_en)
                VALUES (gen_random_uuid(), ?, ?, 'SPAM', 'ABIERTA', ?, now())
                """,
                r.resenaId(),
                vecino,
                clave());
        assertThat(codigo(RechazosDeLaBase.traducir(otraDenuncia))).isEqualTo("AP-CU141-05");
        RuntimeException noEsDeLaBase = new IllegalStateException("otra cosa");
        assertThat(RechazosDeLaBase.traducir(noEsDeLaBase)).isSameAs(noEsDeLaBase);
    }

    @Test
    @DisplayName(
            "rechaza en la base editar una respuesta ya escrita aunque se saltee la aplicación (R-PUB-10, A8) y la traduce a 409 AP-CU141-04")
    void laRespuestaNoSeEdita() {
        ResenaVista r = calificar(compra(comprador, "PAGADA"), comprador, 4, 4, null);
        cu141.responder(r.resenaId(), clave(), "Gracias", contextoDe(representante));
        RuntimeException crudo = capturar(
                "UPDATE publicidad.resena_compra SET respuesta_socio = 'Otra cosa' WHERE id = ?", r.resenaId());
        assertThat(raizDe(crudo)).contains("R-PUB-10");
        assertThat(RechazosDeLaBase.traducir(crudo))
                .isInstanceOf(Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-04"));
        RuntimeException otraClave =
                capturar("UPDATE publicidad.resena_compra SET clave_respuesta = ? WHERE id = ?", clave(), r.resenaId());
        assertThat(codigo(RechazosDeLaBase.traducir(otraClave))).isEqualTo("AP-CU141-04");
    }

    @Test
    @DisplayName(
            "rechaza el reintento de calificar con la clave de otra persona y el de responder con la clave de otro representante (AP-CU141-06): la clave no presta la operación ajena")
    void reintentoConLaClaveDeOtroActor() {
        UUID compra = compra(comprador, "PAGADA");
        String deLaResena = clave();
        ResenaVista r = cu141.calificar(compra, deLaResena, new EntradaResena(4, 4, null), contextoDe(comprador));
        UUID otraPersona = fixtura.usuario();
        assertThatThrownBy(() ->
                        cu141.calificar(compra, deLaResena, new EntradaResena(4, 4, null), contextoDe(otraPersona)))
                .as("misma compra y misma clave, otra persona")
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-06"));

        String deLaRespuesta = clave();
        cu141.responder(r.resenaId(), deLaRespuesta, "Gracias", contextoDe(representante));
        UUID otroRepresentante = fixtura.usuario();
        representar(socio, otroRepresentante, "ACTIVO");
        assertThatThrownBy(() -> cu141.responder(r.resenaId(), deLaRespuesta, "Gracias", contextoDe(otroRepresentante)))
                .as("misma reseña y misma clave, otro representante ACTIVO del mismo socio")
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-06"));
        assertThat(resenasDeLaCompra(compra)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza en la escritura misma (sin llegar al trigger) la reseña de una compra ajena o RETENIDA y la segunda respuesta: el repositorio devuelve falso sin excepción (regla 96.3.2)")
    void laEscrituraYaFiltra() {
        var repositorio = new ResenaDeCompraRepositorio();
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        UUID ajena = compra(fixtura.usuario(), "PAGADA");
        UUID retenida = compra(comprador, "RETENIDA");
        for (UUID compra : List.of(ajena, retenida)) {
            var nueva = new NuevaResena(UUID.randomUUID(), compra, comprador, 5, 5, null, false, clave(), ahora);
            assertThat(sinExcepcion(d -> repositorio.insertarSiCalifica(d, nueva)))
                    .as("ajena y RETENIDA: cero filas, sin que la base tenga que rechazar")
                    .isFalse();
            assertThat(resenasDeLaCompra(compra)).isZero();
        }
        ResenaVista r = calificar(compra(comprador, "PAGADA"), comprador, 4, 4, null);
        cu141.responder(r.resenaId(), clave(), "Gracias", contextoDe(representante));
        assertThat(sinExcepcion(d -> repositorio.responder(d, r.resenaId(), "Otra", representante, clave(), ahora)))
                .as("ya respondida: cero filas, sin que el trigger de inmutabilidad tenga que rechazar")
                .isFalse();
    }

    /** Corre {@code trabajo} en una transaccion que se deshace; si la base rechaza, la prueba falla con esa causa. */
    private boolean sinExcepcion(Function<DSLContext, Boolean> trabajo) {
        return transaccion.execute(estado -> {
            boolean r = trabajo.apply(dsl);
            estado.setRollbackOnly();
            return r;
        });
    }

    private RuntimeException insertarResenaDirecto(UUID compra, UUID autor, String clave) {
        return capturar(
                """
                INSERT INTO publicidad.resena_compra
                    (id, compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por,
                     estrellas_producto, estrellas_socio, estado_moderacion, clave_idempotencia, creada_en,
                     actualizada_en)
                VALUES (gen_random_uuid(), ?, ?, ?, ?, 5, 5, 'PUBLICADA', ?, now(), now())
                """,
                compra,
                oferta,
                socio,
                autor,
                clave);
    }

    /** La excepcion REAL con que la base rechaza la sentencia (dentro de una transaccion que se deshace). */
    private RuntimeException capturar(String sql, Object... parametros) {
        try {
            transaccion.execute(estado -> {
                dsl.execute(sql, parametros);
                estado.setRollbackOnly();
                return null;
            });
        } catch (RuntimeException e) {
            return e;
        }
        throw new AssertionError("la base acepto la sentencia");
    }
}
