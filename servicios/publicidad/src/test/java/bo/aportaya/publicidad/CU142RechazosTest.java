package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.EntradaResena;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.ResenaVista;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Conflicto;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.CursorInvalido;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.RechazosDeLaBase;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-142 · lo que se rechaza (MKT Ola 1, lote L2), contra PostgreSQL real: sin compra entregada no hay sugerencia
 * (R-PUB-11), BOLA en las del socio, el socio que no esta ACTIVO, la clave de otra operacion y el texto que no queda.
 * Datos SINTETICOS.
 */
class CU142RechazosTest extends FixturaDeResenas {

    @Test
    @DisplayName(
            "Dada una persona sin compras entregadas de ese socio · Cuando intenta sugerirle algo · Entonces recibe 409 AP-CU142-01 y no se crea nada")
    void sinCompraEntregada() {
        compra(comprador, "RETENIDA");
        compra(comprador, "LIBERADA");
        UUID[] otro = otroSocio();
        compraDe(comprador, otro[0], otro[1], "PAGADA");

        assertThatThrownBy(() -> cu142.sugerir(socio, clave(), sugerencia("Una idea"), contextoDe(comprador)))
                .isInstanceOf(Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU142-01"));
        assertThat(sugerenciasDe(comprador)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un participante que no representa al socio · Cuando pide las sugerencias del socio · Entonces recibe 404 y no ve ninguna")
    void noRepresentante() {
        compra(comprador, "PAGADA");
        cu142.sugerir(socio, clave(), sugerencia("Una idea"), contextoDe(comprador));
        UUID revocado = fixtura.usuario();
        representar(socio, revocado, "REVOCADO");
        UUID deOtroSocio = otroSocio()[2];

        UUID id = dslFixtura
                .fetchOne("SELECT id FROM publicidad.sugerencia_socio WHERE socio_comercial_id = ?", socio)
                .get(0, UUID.class);
        for (UUID quien : List.of(comprador, revocado, deOtroSocio)) {
            assertThatThrownBy(() -> cu142.delSocio(socio, null, null, contextoDe(quien)))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
            assertThatThrownBy(() -> cu142.marcarLeidas(socio, List.of(id), contextoDe(quien)))
                    .as("marcar leídas tampoco (1.4.0)")
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
        }
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.sugerencia_socio WHERE socio_comercial_id = ? AND estado = 'LEIDA'",
                        socio))
                .as("nadie ajeno la marcó como leída")
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza sugerir a un socio que no existe o no está ACTIVO (404), y su representante tampoco las lista")
    void socioNoActivo() {
        UUID suspendido = fixtura.socio("SUSPENDIDO");
        UUID suRepresentante = fixtura.usuario();
        representar(suspendido, suRepresentante, "ACTIVO");
        assertThatThrownBy(() -> cu142.sugerir(suspendido, clave(), sugerencia("Hola"), contextoDe(comprador)))
                .isInstanceOf(NoEncontrado.class);
        assertThatThrownBy(() -> cu142.sugerir(UUID.randomUUID(), clave(), sugerencia("Hola"), contextoDe(comprador)))
                .isInstanceOf(NoEncontrado.class);
        assertThatThrownBy(() -> cu142.delSocio(suspendido, null, null, contextoDe(suRepresentante)))
                .isInstanceOf(NoEncontrado.class);
        assertThatThrownBy(
                        () -> cu142.marcarLeidas(suspendido, List.of(UUID.randomUUID()), contextoDe(suRepresentante)))
                .isInstanceOf(NoEncontrado.class);
    }

    @Test
    @DisplayName("rechaza un texto que no queda publicable después del filtro (AP-CU142-03) y no crea nada")
    void textoNoPublicable() {
        compra(comprador, "PAGADA");
        assertThatThrownBy(() -> cu142.sugerir(socio, clave(), sugerencia("x@y.bo 76543210"), contextoDe(comprador)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU142-03"));
        assertThat(sugerenciasDe(comprador)).isZero();
    }

    @Test
    @DisplayName(
            "rechaza una clave que ya identifica otra sugerencia, una reseña, una denuncia o una respuesta (AP-CU142-02)")
    void claveDeOtraOperacion() {
        UUID compra = compra(comprador, "PAGADA");
        UUID[] otro = otroSocio();
        compraDe(comprador, otro[0], otro[1], "PAGADA");
        String clave = clave();
        cu142.sugerir(socio, clave, sugerencia("Primera"), contextoDe(comprador));
        assertThatThrownBy(() -> cu142.sugerir(otro[0], clave, sugerencia("Otra"), contextoDe(comprador)))
                .as("misma clave, otro socio")
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU142-02"));
        UUID vecino = fixtura.usuario();
        compraDe(vecino, socio, oferta, "PAGADA");
        assertThatThrownBy(() -> cu142.sugerir(socio, clave, sugerencia("Mía"), contextoDe(vecino)))
                .as("misma clave, otra persona")
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU142-02"));

        String deResena = clave();
        UUID resena = cu141.calificar(compra, deResena, new EntradaResena(5, 5, null), contextoDe(comprador))
                .resenaId();
        assertThatThrownBy(() -> cu142.sugerir(socio, deResena, sugerencia("Otra"), contextoDe(comprador)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU142-02"));
        assertThatThrownBy(() -> cu141.calificar(compra, clave, new EntradaResena(5, 5, null), contextoDe(comprador)))
                .as("la clave de la sugerencia no sirve para calificar")
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU141-06"));

        String deDenuncia = clave();
        cu141.denunciar(resena, deDenuncia, "OTRO", null, contextoDe(fixtura.usuario()));
        assertThatThrownBy(() -> cu142.sugerir(socio, deDenuncia, sugerencia("Otra"), contextoDe(comprador)))
                .as("la clave de una denuncia no sirve para sugerir")
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU142-02"));
        String deRespuesta = clave();
        cu141.responder(resena, deRespuesta, "Gracias", contextoDe(representante));
        assertThatThrownBy(() -> cu142.sugerir(socio, deRespuesta, sugerencia("Otra"), contextoDe(comprador)))
                .as("la clave de una respuesta no sirve para sugerir")
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU142-02"));
        assertThat(sugerenciasDe(comprador)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza un cursor de otra lista en las sugerencias (AP-CU140-05)")
    void cursorAjeno() {
        compra(comprador, "PAGADA");
        cu142.sugerir(socio, clave(), sugerencia("Uno"), contextoDe(comprador));
        cu142.sugerir(socio, clave(), sugerencia("Dos"), contextoDe(comprador));
        String deMias =
                cu142.mias(1, null, contextoDe(comprador)).proximoCursor().orElseThrow();
        assertThatThrownBy(() -> cu142.delSocio(socio, 1, deMias, contextoDe(representante)))
                .isInstanceOf(CursorInvalido.class);
    }

    @Test
    @DisplayName(
            "rechaza en la base una sugerencia sin compra entregada aunque se saltee la aplicación (R-PUB-11) y la traduce a 409 AP-CU142-01")
    void laBaseExigeLaElegibilidad() {
        UUID retenida = compra(comprador, "RETENIDA");
        RuntimeException crudo = null;
        try {
            transaccion.execute(estado -> {
                dsl.execute(
                        """
                        INSERT INTO publicidad.sugerencia_socio
                            (id, socio_comercial_id, compra_a_aliado_id, sugerida_por, tipo, estrellas, texto, estado,
                             clave_idempotencia, creada_en)
                        VALUES (gen_random_uuid(), ?, ?, ?, 'OTRO', 3, 'hola', 'RECIBIDA', ?, now())
                        """,
                        socio,
                        retenida,
                        comprador,
                        clave());
                estado.setRollbackOnly();
                return null;
            });
        } catch (RuntimeException e) {
            crudo = e;
        }
        assertThat(crudo).as("la base tenia que rechazar").isNotNull();
        assertThat(raizDe(crudo)).contains("R-PUB-11");
        assertThat(RechazosDeLaBase.traducir(crudo))
                .isInstanceOf(Conflicto.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU142-01"));
    }

    // ------------------------------------------------------------------ R-PUB-10 en la base (CU-141), junto a R-PUB-11

    @Test
    @DisplayName(
            "rechaza en la base una reseña de una compra RETENIDA aunque se saltee la aplicación (R-PUB-10) y la traduce a 409 AP-CU141-01, nunca a un 500")
    void laBaseExigeLaElegibilidadDeLaResena() {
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
}
