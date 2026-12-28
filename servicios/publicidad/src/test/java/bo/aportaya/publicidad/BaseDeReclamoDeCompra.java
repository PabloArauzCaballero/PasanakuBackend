package bo.aportaya.publicidad;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.aplicacion.CU162ReclamoDeEntrega;
import bo.aportaya.publicidad.consumo.ConsumidorDeResolucionesKafka;
import bo.aportaya.publicidad.dominio.RetencionEnReclamo;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.ReclamoDeEntregaRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.AutorizacionDeEntrega;
import bo.aportaya.publicidad.socios.aplicacion.RolesDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/** Armado comun de las pruebas de CU-162 del lado de la compra: PostgreSQL real y nucleo como doble declarado. */
abstract class BaseDeReclamoDeCompra extends BaseDeCompras {

    static final String MOTIVO = "Entregado en la puerta y sin codigo.";

    DobleDeReclamosDeNucleo retenciones;
    CU162ReclamoDeEntrega cu162;
    ConsumidorDeResolucionesKafka resoluciones;

    @BeforeEach
    void prepararReclamos() {
        dslFixtura.execute(
                """
                INSERT INTO catalogo.dia_no_habil (id, fecha, descripcion, alcance)
                SELECT gen_random_uuid(), make_date(extract(year FROM now())::int, 1, 1), 'SINTETICO', 'NACIONAL'
                 WHERE NOT EXISTS (SELECT 1 FROM catalogo.dia_no_habil
                                    WHERE extract(year FROM fecha) = extract(year FROM now()))
                """);
        retenciones = new DobleDeReclamosDeNucleo();
        cu162 = servicio(retenciones, true);
        resoluciones = consumidorDe(cu162);
    }

    CU162ReclamoDeEntrega servicio(RetencionEnReclamo nucleoDeReclamos, boolean habilitado) {
        return new CU162ReclamoDeEntrega(
                cu139,
                new CompraAAliadoRepositorio(),
                new ReclamoDeEntregaRepositorio(),
                nucleoDeReclamos,
                nucleo,
                new AutorizacionDeEntrega(new RolesDelSocio(new VinculosDelSocioRepositorio())),
                eventosDelReclamo(),
                3,
                habilitado);
    }

    ConsumidorDeResolucionesKafka consumidorDe(CU162ReclamoDeEntrega servicio) {
        return new ConsumidorDeResolucionesKafka(new Datos(dsl), servicio, transaccion.getTransactionManager());
    }

    // ------------------------------------------------------------------ apoyo

    CU162ReclamoDeEntrega.Abierto reclamar(Vista compra) {
        return cu162.reclamar(socio, compra.compraId(), MOTIVO, contextoDe(representante));
    }

    UUID reclamoDe(Vista compra) {
        return dslFixtura
                .fetchOne("SELECT reclamo_id FROM publicidad.compra_a_aliado WHERE id = ?", compra.compraId())
                .get(0, UUID.class);
    }

    static String resolucion(Vista compra, UUID reclamo, String aFavorDe) {
        return "{\"reclamoId\":\"" + reclamo + "\",\"compraId\":\"" + compra.compraId() + "\",\"resolucion\":\""
                + aFavorDe + "\"}";
    }

    List<JsonNode> eventos(String hecho, UUID reclamo) throws IOException {
        List<JsonNode> todos = new ArrayList<>();
        for (var f : dslFixtura.fetch(
                "SELECT payload::text FROM publicidad.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                "publicidad.reclamo_de_entrega_" + hecho,
                reclamo)) {
            todos.add(JSON.readTree(f.get(0, String.class)));
        }
        return todos;
    }
}
