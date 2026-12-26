package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.aplicacion.AnuncioNoEncontrado;
import bo.aportaya.publicidad.dominio.LugarDeAnuncio;
import bo.aportaya.publicidad.dominio.PublicoDeAnuncio;
import bo.aportaya.publicidad.dominio.anuncios.AnuncioMostrado;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-113 · que anuncio ve cada persona en la app, con el rol real {@code svc_publicidad}. */
class CU113EnLaAppTest extends EscenarioDeAnuncios {

    private ContextoSesion ana;

    @BeforeEach
    void alguienQueMira() {
        ana = contextoDe(fixtura.usuario());
    }

    @Test
    @DisplayName(
            "Dado un anuncio aprobado de un socio · Cuando una persona mira ese lugar de la app · Entonces ve su título, su imagen, el nombre del socio y a dónde lleva")
    void correcto() {
        enElAire(pedido());

        var vista = mira(ana, null).orElseThrow();

        assertThat(vista.titulo()).isEqualTo("Llevate dos");
        assertThat(vista.socioId()).contains(socioId);
        assertThat(vista.nombreDelSocio()).isPresent();
        assertThat(comoServicio(() -> app.imagen(vista.impresionId(), ana)).tipoMime())
                .isEqualTo("image/png");
    }

    @Test
    @DisplayName(
            "Dado un lugar para un solo anuncio y dos socios · Cuando el que lo ocupa llega a su límite del mes · Entonces se muestra el del otro, y al recuperar saldo el primero espera su turno")
    void sinSaldoDelMesDejaElLugar() {
        dslFixtura.execute(
                "UPDATE publicidad.espacio_publicitario SET capacidad_maxima_simultanea = 1 WHERE codigo LIKE 'INI-%' AND activo");
        UUID primero = enElAire(pedido());
        UUID cuentaDelPrimero = cuentaId;
        assertThat(mira(ana, null)).isPresent();
        cambiarDeSocio();
        UUID segundo = enElAire(pedido());
        assertThat(noSale(segundo)).isEqualTo("SIN_LUGAR");

        saldoDelMes(cuentaDelPrimero, "0.0100");
        assertThat(noSale(primero)).isEqualTo("LIMITE_DEL_MES");
        assertThat(noSale(segundo)).isEmpty();
        assertThat(ocupados()).isZero();
        assertThat(mira(ana, null).orElseThrow().socioId()).contains(socioId);

        saldoDelMes(cuentaDelPrimero, "9.0000");
        assertThat(ocupados()).as("no vuelven los dos a la vez").isEqualTo(1);
        assertThat(noSale(primero)).isEqualTo("SIN_LUGAR");
        assertThat(mira(ana, null).orElseThrow().socioId()).contains(socioId);
    }

    @Test
    @DisplayName("cuadre: con lo justo para una vista mas todavia ocupa su lugar")
    void conLoJustoSigue() {
        enElAire(pedido());
        assertThat(mira(ana, null)).isPresent();

        saldoDelMes(cuentaId, "0.0200");
        assertThat(ocupados()).isEqualTo(1);
        assertThat(mira(ana, null)).isPresent();
        assertThat(ocupados()).isZero();
    }

    private void saldoDelMes(UUID cuenta, String queda) {
        dslFixtura.execute(
                """
                UPDATE publicidad.cuenta_publicitaria SET limite_gasto_mensual = 10.00, saldo_consumido_mes = 10 - ?::numeric,
                mes_consumido = to_char(now() AT TIME ZONE 'America/La_Paz', 'YYYY-MM') WHERE id = ?
                """,
                queda,
                cuenta);
    }

    private String noSale(UUID campanaId) {
        return comoServicio(() -> gestion.ver(campanaId, operadora)).noSalePor().orElse("");
    }

    private int ocupados() {
        return comoServicio(() -> gestion.lugares(operadora)).stream()
                .filter(l -> l.lugar() == LugarDeAnuncio.INICIO)
                .findFirst()
                .orElseThrow()
                .ocupados();
    }

    @Test
    @DisplayName(
            "reintento: con la misma clave es la misma vista y se cobra una vez; con la clave de otro no se ve la suya")
    void reintento() {
        UUID id = enElAire(pedido());
        UUID clave = UUID.randomUUID();

        var una = comoServicio(() -> app.mostrar(LugarDeAnuncio.INICIO, null, clave, ana))
                .orElseThrow();
        var otra = comoServicio(() -> app.mostrar(LugarDeAnuncio.INICIO, null, clave, ana))
                .orElseThrow();
        var beto = contextoDe(fixtura.usuario());
        var ajena = comoServicio(() -> app.mostrar(LugarDeAnuncio.INICIO, null, clave, beto))
                .orElseThrow();

        assertThat(otra.impresionId()).isEqualTo(una.impresionId());
        assertThat(ajena.impresionId()).isNotEqualTo(una.impresionId());
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.campana_publicitaria WHERE id = ? AND presupuesto_consumido = 0.04",
                        id))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un tope de veces por persona y por día · Cuando una persona ya lo vio esa cantidad · Entonces no lo ve más ese día y las demás sí")
    void topePorPersona() {
        var pedido = pedido();
        pedido.tope = 2;
        enElAire(pedido);

        assertThat(mira(ana, null)).isPresent();
        assertThat(mira(ana, null)).isPresent();
        assertThat(mira(ana, null)).isEmpty();
        assertThat(mira(contextoDe(fixtura.usuario()), null)).isPresent();
    }

    @Test
    @DisplayName("Dada una campaña con fechas · Cuando todavía no empezó o ya terminó · Entonces no se muestra")
    void fechas() {
        var futuro = pedido();
        futuro.inicio = OffsetDateTime.now().plusHours(1);
        UUID id = enElAire(futuro);
        assertThat(mira(ana, null)).isEmpty();

        dslFixtura.execute(
                "UPDATE publicidad.campana_publicitaria SET fecha_inicio = now() - interval '2 days', fecha_fin = now() - interval '1 minute' WHERE id = ?",
                id);
        assertThat(mira(ana, null)).isEmpty();

        dslFixtura.execute(
                "UPDATE publicidad.campana_publicitaria SET fecha_fin = now() + interval '1 day' WHERE id = ?", id);
        assertThat(mira(ana, null)).isPresent();
    }

    @Test
    @DisplayName(
            "Dado un anuncio con un público elegido · Cuando mira alguien que no es de ese público · Entonces no se le muestra")
    void publico() {
        var paraAndroid = pedido();
        paraAndroid.publico = PublicoDeAnuncio.ANDROID;
        UUID id = enElAire(paraAndroid);

        assertThat(mira(ana, "IPHONE")).isEmpty();
        assertThat(mira(ana, null)).isEmpty();
        assertThat(mira(ana, "ANDROID")).isPresent();

        dslFixtura.execute(
                """
                WITH raro AS (
                  INSERT INTO publicidad.segmento_audiencia (nombre, criterios, reutilizable)
                  VALUES ('Raro', '{"ciudad": "X"}'::jsonb, false) RETURNING id)
                UPDATE publicidad.conjunto_anuncios SET segmento_audiencia_id = (SELECT id FROM raro)
                 WHERE campana_publicitaria_id = ?
                """,
                id);
        assertThat(mira(ana, "ANDROID")).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un conjunto_anuncios que se agotó ayer · Cuando alguien mira el lugar hoy · Entonces se muestra otra vez sin que nadie lo reactive")
    void seRenuevaCadaDia() {
        var pedido = pedido();
        pedido.diario = "0.02";
        UUID id = enElAire(pedido);
        assertThat(mira(ana, null)).isPresent();
        assertThat(mira(ana, null)).isEmpty();
        assertThat(estadoDelConjunto(id)).isEqualTo("AGOTADO");

        // La impresion es append-only: para que sea de ayer se corre el reloj de la fila como dueño de la base.
        dslFixtura.transaction(t -> {
            t.dsl().execute("SET LOCAL session_replication_role = replica");
            t.dsl()
                    .execute(
                            """
                    UPDATE publicidad.impresion_anuncio SET mostrada_en = mostrada_en - interval '1 day'
                     WHERE anuncio_id IN (SELECT a.id FROM publicidad.anuncio a
                             JOIN publicidad.conjunto_anuncios c ON c.id = a.conjunto_anuncios_id
                            WHERE c.campana_publicitaria_id = ?)
                    """,
                            id);
        });

        assertThat(mira(ana, null)).isPresent();
        assertThat(estadoDelConjunto(id)).isEqualTo("ACTIVO");
    }

    @Test
    @DisplayName("reintento: dos toques sobre una vista son un clic y un solo cobro")
    void unToquePorVista() {
        var pedido = pedido();
        pedido.porToque = true;
        pedido.precio = "3.00";
        UUID id = enElAire(pedido);
        var vista = mira(ana, null).orElseThrow();

        toca(vista, ana);
        toca(vista, ana);

        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.clic_anuncio WHERE impresion_id = ?",
                        vista.impresionId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.campana_publicitaria WHERE id = ? AND presupuesto_consumido = 3.00",
                        id))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza: la vista de otra persona no se toca ni se le ve la imagen, y se contesta como si no existiera")
    void loAjeno() {
        enElAire(pedido());
        var vista = mira(ana, null).orElseThrow();
        var beto = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> toca(vista, beto)).isInstanceOf(AnuncioNoEncontrado.class);
        assertThatThrownBy(() -> comoServicio(() -> app.imagen(vista.impresionId(), beto)))
                .isInstanceOf(AnuncioNoEncontrado.class);
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.clic_anuncio WHERE impresion_id = ?",
                        vista.impresionId()))
                .isZero();
    }

    private Optional<AnuncioMostrado> mira(ContextoSesion quien, String plataforma) {
        return comoServicio(() -> app.mostrar(LugarDeAnuncio.INICIO, plataforma, UUID.randomUUID(), quien));
    }

    private void toca(AnuncioMostrado vista, ContextoSesion quien) {
        comoServicio(() -> {
            app.tocar(vista.impresionId(), quien);
            return null;
        });
    }

    private String estadoDelConjunto(UUID campanaId) {
        return dslFixtura
                .fetchOne(
                        "SELECT estado FROM publicidad.conjunto_anuncios WHERE campana_publicitaria_id = ?", campanaId)
                .get(0, String.class);
    }
}
