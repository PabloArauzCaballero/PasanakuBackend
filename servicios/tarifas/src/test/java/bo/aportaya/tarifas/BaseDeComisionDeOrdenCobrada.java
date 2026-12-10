package bo.aportaya.tarifas;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.EntradaCotizacion;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.SalidaCotizacion;
import bo.aportaya.tarifas.aplicacion.DevengarComisionDeOrdenCobrada;
import bo.aportaya.tarifas.aplicacion.DevengarComisionDeOrdenCobrada.OrdenCobrada;
import bo.aportaya.tarifas.aplicacion.DevengarComisionDeOrdenCobrada.Resultado;
import bo.aportaya.tarifas.infraestructura.CotizacionRepositorio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;

/** H3.S8.M3 · armado compartido de las pruebas del devengo de la comision de una orden de cobro. */
abstract class BaseDeComisionDeOrdenCobrada extends BaseDeTarifas {

    protected DevengarComisionDeOrdenCobrada consumidor;

    protected final List<UUID> misGrupos = new java.util.ArrayList<>();

    @AfterEach
    void limpiar() {
        // El devengo y su cargo son append-only (R-AUD-01) y cuelgan del grupo: limpiar la base DE PRUEBA exige
        // saltearse esa
        // barrera, solo aca y como superusuario (replica desactiva los triggers dentro de esta unica sentencia), igual
        // que
        // FixturaDeAportes. Se borra solo lo de los grupos de esta prueba.
        for (UUID grupo : misGrupos) {
            dsl.execute(
                    """
                    DO $$ BEGIN SET LOCAL session_replication_role = replica;
                      DELETE FROM tarifas.cargo_comision WHERE devengo_id IN (SELECT id FROM tarifas.devengo_comision WHERE grupo_id = '%s');
                      DELETE FROM tarifas.devengo_comision WHERE grupo_id = '%s'; END $$"""
                            .formatted(grupo, grupo));
        }
        misGrupos.clear();
        fixtura.limpiar();
    }

    protected DevengarComisionDeOrdenCobrada consumidor() {
        if (consumidor == null) {
            consumidor = new DevengarComisionDeOrdenCobrada(new Datos(dsl), new CotizacionRepositorio(), devengoCU);
        }
        return consumidor;
    }

    protected static String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    protected static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    /** Un tarifario con UN concepto porcentual sobre el hecho del aporte: 2,50 % (SINTETICO de prueba) mas IVA encima. */
    protected record Caso(String codigoTarifario, String hecho, UUID usuario, UUID grupo, ContextoSesion ctx) {}

    protected Caso caso() {
        String codigoTarifario = "TAR-" + corto();
        String hecho = "APORTE-" + corto();
        UUID tarifario = fixtura.tarifarioVigente(codigoTarifario);
        UUID hechoId = fixtura.hechoGenerador(hecho);
        UUID redondeo = fixtura.politicaDeRedondeo("CENT-" + corto(), "0.01", "BANCARIO");
        fixtura.conceptoPorcentual(
                tarifario,
                hechoId,
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-APORTE",
                "0.0250",
                null,
                null,
                true,
                false,
                "PLATAFORMA_ASUME");
        if (contar("SELECT count(*)::int FROM catalogo.impuesto WHERE codigo = 'IVA'") == 0) {
            facturacion.impuesto("IVA", "0.13");
        }
        fixtura.activar(tarifario);
        UUID usuario = fixtura.usuario();
        UUID grupo = escenario.grupo();
        misGrupos.add(grupo);
        return new Caso(codigoTarifario, hecho, usuario, grupo, contextoDe(usuario));
    }

    /** Lo que hace aportes al armar la orden: cotizar la CUOTA (sin descuento ni segmento) contra el periodo. */
    protected SalidaCotizacion cotizarComoAportes(Caso c, String cuota, String clave) {
        return transaccion.execute(t -> cotizacionCU.cotizar(
                new EntradaCotizacion(
                        clave,
                        c.codigoTarifario(),
                        c.hecho(),
                        "PERIODO",
                        UUID.randomUUID(),
                        bob(cuota),
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()),
                c.ctx()));
    }

    protected OrdenCobrada cobrada(Caso c, SalidaCotizacion cot, UUID evento, UUID orden, OffsetDateTime cobradoEn) {
        return new OrdenCobrada(
                evento,
                UUID.randomUUID(),
                orden,
                UUID.randomUUID(),
                c.grupo(),
                c.usuario(),
                cot.cotizacionId(),
                cot.montoTotal(),
                cobradoEn);
    }

    protected Resultado procesar(OrdenCobrada o) {
        return transaccion.execute(t -> consumidor().procesar(o));
    }

    protected int devengosDe(UUID cotizacion) {
        return contar("SELECT count(*)::int FROM tarifas.devengo_comision WHERE cotizacion_id = ?", cotizacion);
    }

    // ---------------------------------------------------------------- correcto

}
