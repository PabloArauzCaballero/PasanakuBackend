package bo.aportaya.garantia;

import bo.aportaya.garantia.aplicacion.IngresoAlFondo;
import bo.aportaya.garantia.aplicacion.IngresoAlFondo.AporteAplicado;
import bo.aportaya.garantia.aplicacion.IngresoAlFondo.Resultado;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.util.UUID;

/** Lo que comparten las pruebas del ingreso al fondo: el fondo sintetico, los eventos y las lecturas. */
abstract class BaseDeIngresoAlFondo extends BaseDeGarantia {

    final IngresoAlFondo ingreso = new IngresoAlFondo(new Datos(dsl), new FondoRepositorio(), Reloj.delSistema());

    record Fondo(UUID grupoId, UUID fondoId) {}

    Fondo fondoCon(String saldo) {
        var escenario = fixtura.escenario(fixtura.usuario());
        return new Fondo(escenario.grupoId(), fixtura.fondo(escenario.grupoId(), saldo));
    }

    AporteAplicado alFondo(UUID grupo, String monto, Moneda moneda) {
        return new AporteAplicado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                grupo,
                Dinero.de(monto, moneda),
                "FONDO_GARANTIA");
    }

    Resultado anotar(AporteAplicado e) {
        return transaccion.execute(t -> ingreso.anotar(e));
    }

    BigDecimal saldoDisponible(UUID fondo) {
        return (BigDecimal) dslFixtura
                .fetchOne("SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id = ?", fondo)
                .get(0);
    }

    BigDecimal totalAportado(UUID fondo) {
        return (BigDecimal) dslFixtura
                .fetchOne("SELECT total_aportado FROM garantia.fondo_garantia WHERE id = ?", fondo)
                .get(0);
    }

    int recargosDelFondo(UUID fondo) {
        return contar(
                "SELECT count(*)::int FROM garantia.movimiento_fondo WHERE fondo_id = ? AND tipo = 'RECARGO_MORA'",
                fondo);
    }

    int marcas(UUID evento) {
        return contar("SELECT count(*)::int FROM garantia.evento_consumido WHERE id_evento = ?", evento);
    }

    int ajustesDelFondo(UUID fondo) {
        return contar(
                "SELECT count(*)::int FROM garantia.movimiento_fondo WHERE fondo_id = ? AND tipo = 'AJUSTE_CONTABLE'",
                fondo);
    }

    Resultado revertir(IngresoAlFondo.TransaccionReversada r) {
        return transaccion.execute(t -> ingreso.revertir(r));
    }
}
