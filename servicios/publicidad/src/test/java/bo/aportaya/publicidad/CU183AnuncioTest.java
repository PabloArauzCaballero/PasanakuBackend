package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.dominio.LugarDeAnuncio;
import bo.aportaya.publicidad.dominio.PublicoDeAnuncio;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-183 · armar, repetir, rechazar, pausar y medir un anuncio, con el rol real {@code svc_publicidad}. */
class CU183AnuncioTest extends EscenarioDeAnuncios {

    @Test
    @DisplayName(
            "Dado los lugares y públicos de la app · Cuando se arma un anuncio · Entonces se eligen por su nombre, y los de compras solo si están habilitados")
    void catalogos() {
        var lugares = comoServicio(() -> gestion.lugares(operadora));
        assertThat(lugares).anySatisfy(l -> {
            assertThat(l.lugar()).isEqualTo(LugarDeAnuncio.INICIO);
            assertThat(l.capacidad()).isEqualTo(2);
            assertThat(l.ocupados()).isZero();
        });
        assertThat(comoServicio(() -> gestion.publicos(operadora)))
                .extracting(p -> p.publico())
                .contains(PublicoDeAnuncio.TODAS)
                .doesNotContain(PublicoDeAnuncio.SIN_COMPRAS, PublicoDeAnuncio.COMPRO_EN_LA_TIENDA);
        assertThat(comoServicio(() -> gestion(true).publicos(operadora)))
                .extracting(p -> p.publico())
                .contains(PublicoDeAnuncio.SIN_COMPRAS);
    }

    @Test
    @DisplayName("reintento: crear dos veces con la misma clave deja un solo anuncio; con otro contenido, 409")
    void idempotencia() {
        UUID clave = UUID.randomUUID();
        var pedido = pedido();

        var uno = comoServicio(() -> gestion.crear(pedido.armar(), clave, operadora));
        var otro = comoServicio(() -> gestion.crear(pedido.armar(), clave, operadora));

        assertThat(uno.estado()).isEqualTo("EN_REVISION");
        assertThat(uno.topePorPersonaDia()).contains(3);
        assertThat(otro.campanaId()).isEqualTo(uno.campanaId());
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.campana_publicitaria WHERE cuenta_publicitaria_id = ?",
                        cuentaId))
                .isEqualTo(1);
        pedido.total = "900.00";
        assertThatThrownBy(() -> comoServicio(() -> gestion.crear(pedido.armar(), clave, operadora)))
                .isInstanceOf(ConflictoDeEstado.class);
    }

    @Test
    @DisplayName("rechaza: fechas al reves, diario mayor al total, moneda de otra cuenta, precio que se redondea")
    void datosInvalidos() {
        rechaza(p -> p.fin = p.inicio.minusMinutes(1), "posterior al inicio");
        rechaza(p -> p.diario = "500.01", "mas que el total");
        rechaza(p -> p.moneda = "USD", "es en BOB");
        rechaza(p -> p.precio = "0.05", "de a 10 centavos");
        rechaza(p -> p.publico = PublicoDeAnuncio.SIN_COMPRAS, "publico no esta disponible");
        rechaza(
                p -> {
                    p.porToque = true;
                    p.precio = "50.01";
                },
                "no saldria nunca");
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.campana_publicitaria WHERE cuenta_publicitaria_id = ?",
                        cuentaId))
                .isZero();
    }

    @Test
    @DisplayName("rechaza · R-PUB-32 · el paquete del negocio no incluye publicidad: lo dice antes de llegar a la base")
    void paqueteSinPublicidad() {
        UUID paquete = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO publicidad.paquete_socio
                    (id, codigo, nombre, descripcion, incluye_chat, incluye_publicidad, incluye_importacion,
                     todas_las_categorias, estado, version, creado_en)
                VALUES (?, ?, 'Sin publicidad', 'De prueba', true, false, true, true, 'ACTIVO', 0, now())
                """,
                paquete,
                "SINPUB-" + paquete.toString().substring(0, 8));
        dslFixtura.execute(
                "UPDATE publicidad.paquete_asignado_socio SET paquete_socio_id = ? WHERE socio_comercial_id = ? AND vigente_hasta IS NULL",
                paquete,
                socioId);
        var pedido = pedido();

        assertThatThrownBy(() -> comoServicio(() -> gestion.crear(pedido.armar(), UUID.randomUUID(), operadora)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU175-06"));
    }

    @Test
    @DisplayName(
            "Dada una imagen que nadie aprobó · Cuando se arma un anuncio con ella · Entonces responde 422 IMAGEN_SIN_APROBAR y no se crea la campaña")
    void imagenSinAprobar() {
        var pedido = new Pedido(imagenSubida());
        assertThatThrownBy(() -> comoServicio(() -> gestion.crear(pedido.armar(), UUID.randomUUID(), operadora)))
                .hasMessageContaining("ya este aprobada");
    }

    @Test
    @DisplayName(
            "Dado un anuncio que vieron dos personas y tocó una · Cuando se mira su desempeño · Entonces dice 50 % y lo gastado al centavo")
    void desempeno() {
        UUID id = enElAire(pedido());
        var ana = contextoDe(fixtura.usuario());
        var vista = comoServicio(() -> app.mostrar(LugarDeAnuncio.INICIO, null, UUID.randomUUID(), ana))
                .orElseThrow();
        comoServicio(() -> app.mostrar(LugarDeAnuncio.INICIO, null, UUID.randomUUID(), contextoDe(fixtura.usuario())));
        comoServicio(() -> {
            app.tocar(vista.impresionId(), ana);
            return null;
        });

        var medido = comoServicio(() -> gestion.ver(id, operadora)).desempeno();
        assertThat(medido.vistas()).isEqualTo(2);
        assertThat(medido.personas()).isEqualTo(2);
        assertThat(medido.toques()).isEqualTo(1);
        assertThat(medido.porcentajeDeToques().orElseThrow()).isEqualByComparingTo("50.00");
        assertThat(medido.gastado()).isEqualByComparingTo("0.04");
        assertThat(comoServicio(() -> gestion.listar(null, null, 50, operadora)))
                .anySatisfy(a -> assertThat(a.campanaId()).isEqualTo(id));
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.campana_publicitaria WHERE id = ? AND presupuesto_consumido = 0.04",
                        id))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un anuncio que está saliendo · Cuando se lo pausa y después se lo reanuda · Entonces deja de verse y vuelve a verse")
    void pausa() {
        UUID id = enElAire(pedido());
        var ana = contextoDe(fixtura.usuario());

        assertThat(comoServicio(() -> gestion.pausar(id, true, operadora)).estado())
                .isEqualTo("PAUSADA");
        assertThat(comoServicio(() -> gestion.pausar(id, true, operadora)).estado())
                .isEqualTo("PAUSADA");
        assertThat(comoServicio(() -> app.mostrar(LugarDeAnuncio.INICIO, null, UUID.randomUUID(), ana)))
                .isEmpty();

        comoServicio(() -> gestion.reanudar(id, true, operadora));
        assertThat(comoServicio(() -> app.mostrar(LugarDeAnuncio.INICIO, null, UUID.randomUUID(), ana)))
                .isPresent();
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.evento_dominio WHERE agregado_id = ? AND tipo = 'publicidad.campana_pausada'",
                        id))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un anuncio que pausó la plataforma · Cuando quien anuncia quiere volver a mostrarlo · Entonces responde 422 PAUSA_DE_LA_PLATAFORMA y sigue en pausa")
    void laPausaDeLaPlataformaNoSeDeshace() {
        UUID id = enElAire(pedido());
        var pausado = comoServicio(() -> gestion.pausar(id, true, operadora));
        assertThat(pausado.pausadoPorLaPlataforma()).isTrue();

        assertThatThrownBy(() -> comoServicio(() -> gestion.reanudar(id, false, duena)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU183-08"));
        // Volver a pausarlo no lo hace suyo.
        comoServicio(() -> gestion.pausar(id, false, duena));
        assertThatThrownBy(() -> comoServicio(() -> gestion.reanudar(id, false, duena)))
                .hasMessageContaining("solo la plataforma");
        assertThat(comoServicio(() -> gestion.ver(id, duena)).estado()).isEqualTo("PAUSADA");

        assertThat(comoServicio(() -> gestion.reanudar(id, true, operadora)).estado())
                .isEqualTo("ACTIVA");
    }

    @Test
    @DisplayName(
            "Dado un anuncio que pausó quien anuncia · Cuando lo quiere volver a mostrar · Entonces puede, salvo que la plataforma también lo haya pausado")
    void suPropiaPausa() {
        UUID id = enElAire(pedido());
        assertThat(comoServicio(() -> gestion.pausar(id, false, duena)).pausadoPorLaPlataforma())
                .isFalse();
        var vuelto = comoServicio(() -> gestion.reanudar(id, false, duena));
        assertThat(vuelto.estado()).isEqualTo("ACTIVA");
        assertThat(vuelto.pausadoPorLaPlataforma()).isFalse();

        comoServicio(() -> gestion.pausar(id, false, duena));
        assertThat(comoServicio(() -> gestion.pausar(id, true, operadora)).pausadoPorLaPlataforma())
                .isTrue();
        assertThatThrownBy(() -> comoServicio(() -> gestion.reanudar(id, false, duena)))
                .hasMessageContaining("solo la plataforma");
    }

    @Test
    @DisplayName("rechaza · la misma clave con otras fechas, publico, tope o cobro no devuelve el anuncio viejo")
    void claveConOtroPedido() {
        UUID clave = UUID.randomUUID();
        var original = pedido();
        var creado = comoServicio(() -> gestion.crear(original.armar(), clave, operadora));
        assertThat(comoServicio(() -> gestion.crear(original.armar(), clave, operadora))
                        .campanaId())
                .isEqualTo(creado.campanaId());

        List<Consumer<Pedido>> cambios = List.of(
                p -> p.inicio = original.inicio.plusHours(1),
                p -> p.fin = original.fin.plusDays(1),
                p -> p.publico = PublicoDeAnuncio.ANDROID,
                p -> p.tope = original.tope + 1,
                p -> p.porToque = true,
                p -> p.cuenta = UUID.randomUUID());
        for (var cambio : cambios) {
            var otro = new Pedido(original.imagen);
            otro.inicio = original.inicio;
            otro.fin = original.fin;
            cambio.accept(otro);
            assertThatThrownBy(() -> comoServicio(() -> gestion.crear(otro.armar(), clave, operadora)))
                    .isInstanceOf(ConflictoDeEstado.class)
                    .hasMessageContaining("otro anuncio");
        }
    }

    @Test
    @DisplayName(
            "Dado un anuncio de antes, sin autor, que está saliendo · Cuando se lo mira, se lo pausa y se lo reanuda"
                    + " · Entonces sigue saliendo hasta que se pausa, no vuelve a salir, y su copia sí se puede aprobar")
    void sinAutorSigueSaliendoPeroNoVuelve() {
        var pedido = pedido();
        UUID id = enElAire(pedido);
        borrarElAutor(id);
        var ana = contextoDe(fixtura.usuario());

        assertThat(comoServicio(() -> app.mostrar(LugarDeAnuncio.INICIO, null, UUID.randomUUID(), ana)))
                .isPresent();
        assertThat(comoServicio(() -> gestion.ver(id, operadora)).sinAutor()).isTrue();
        comoServicio(() -> gestion.pausar(id, true, operadora));
        assertThatThrownBy(() -> comoServicio(() -> gestion.reanudar(id, true, operadora)))
                .hasMessageContaining("no tiene autor registrado");
        assertThat(comoServicio(() -> gestion.ver(id, operadora)).estado()).isEqualTo("PAUSADA");

        UUID copia = enElAire(pedido);
        assertThat(copia).isNotEqualTo(id);
        assertThat(comoServicio(() -> gestion.ver(copia, operadora)).sinAutor()).isFalse();
    }

    @Test
    @DisplayName("rechaza · R-PUB-04 · R-PUB-05 · un anuncio en revision no se reanuda a escondidas de quien aprueba")
    void reanudarNoAprueba() {
        var pedido = pedido();
        UUID id = comoServicio(() -> gestion.crear(pedido.armar(), UUID.randomUUID(), operadora))
                .campanaId();
        assertThatThrownBy(() -> comoServicio(() -> gestion.reanudar(id, true, operadora)))
                .isInstanceOf(ConflictoDeEstado.class);
    }

    @Test
    @DisplayName(
            "Dado un anuncio aprobado que nadie vio · Cuando se mira su desempeño · Entonces dice «sin medición» y no muestra ningún porcentaje")
    void sinVistas() {
        UUID id = enElAire(pedido());
        var medido = comoServicio(() -> gestion.ver(id, operadora)).desempeno();
        assertThat(medido.sinMedicion()).isTrue();
        assertThat(medido.porcentajeDeToques()).isEmpty();
    }

    private void rechaza(Consumer<Pedido> cambio, String porque) {
        var pedido = pedido();
        cambio.accept(pedido);
        assertThatThrownBy(() -> comoServicio(() -> gestion.crear(pedido.armar(), UUID.randomUUID(), operadora)))
                .hasMessageContaining(porque);
    }
}
