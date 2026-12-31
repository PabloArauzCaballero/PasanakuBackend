package bo.aportaya.garantia;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica.CuotaImpaga;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica.Resultado;
import bo.aportaya.garantia.aplicacion.RecuperacionDeLaDeudaConElFondo;
import bo.aportaya.garantia.infraestructura.CoberturaRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.math.BigDecimal;
import java.util.UUID;

/** Piezas comunes de las pruebas de cobertura y subrogacion (F3.S3.M2/M3). Datos SINTETICOS. */
abstract class BaseDeCobertura extends BaseDeGarantia {

    protected static final int DIAS_PARA_EXIGIR = 30;
    protected static final int ANIOS_PRESCRIPCION = 5;

    protected record Caso(
            UUID usuario, UUID participante, UUID grupo, UUID periodo, UUID obligacion, UUID registro, UUID fondo) {}

    protected CoberturaAutomatica servicio() {
        return new CoberturaAutomatica(
                new Datos(dsl),
                new FondoRepositorio(),
                new CoberturaRepositorio(),
                new ExpedienteRepositorio(),
                firmeza,
                new Outbox("garantia"),
                Reloj.delSistema(),
                DIAS_PARA_EXIGIR,
                ANIOS_PRESCRIPCION);
    }

    protected RecuperacionDeLaDeudaConElFondo recuperacion() {
        return new RecuperacionDeLaDeudaConElFondo(
                new Datos(dsl),
                new DeudaRepositorio(),
                new FondoRepositorio(),
                new Outbox("garantia"),
                Reloj.delSistema());
    }

    protected Caso caso(String saldoDelFondo) {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        UUID fondo = fixtura.fondo(e.grupoId(), saldoDelFondo);
        fixtura.aportarAlFondo(fondo, e.participanteId(), saldoDelFondo, saldoDelFondo);
        var registro = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + SufijoUnico.nuevo(),
                        usuario,
                        e.participanteId(),
                        e.grupoId(),
                        e.periodoId(),
                        e.cupoId(),
                        e.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("500.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));
        return new Caso(
                usuario,
                e.participanteId(),
                e.grupoId(),
                e.periodoId(),
                e.obligacionId(),
                registro.expedienteId(),
                fondo);
    }

    protected CuotaImpaga cuota(Caso c, String monto, int diasDesdeElFinDeGracia) {
        return new CuotaImpaga(
                c.grupo(),
                c.registro(),
                c.obligacion(),
                c.periodo(),
                c.participante(),
                c.usuario(),
                Dinero.de(monto, Moneda.BOB),
                Reloj.delSistema().hoy().minusDays(diasDesdeElFinDeGracia),
                UUID.randomUUID());
    }

    protected Resultado cubrir(CuotaImpaga q) {
        return transaccion.execute(t -> servicio().cubrir(q));
    }

    protected Dinero deudaViva(Caso c) {
        return transaccion.execute(
                t -> recuperacion().deudaConElFondo(c.participante(), Moneda.BOB, UUID.randomUUID()));
    }

    /** Un pago real de la obligacion del caso: el abono lo referencia por clave foranea. */
    protected UUID pago(Caso c, String monto) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO aportes.pago (id, obligacion_id, clave_idempotencia, monto, moneda, canal, estado,
                                          fecha_hora_pago, referencia_proveedor)
                VALUES (?, ?, ?, ?, 'BOB', 'QR_INTEROPERABLE', 'ACREDITADO', now(), ?)
                """,
                id,
                c.obligacion(),
                "fixtura-" + id,
                new BigDecimal(monto),
                "ref-" + id);
        return id;
    }

    protected BigDecimal saldo(Caso c) {
        return (BigDecimal) dslFixtura
                .fetchOne("SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id = ?", c.fondo())
                .get(0);
    }

    protected int movimientos(Caso c) {
        return contar(
                "SELECT count(*) FROM garantia.movimiento_fondo WHERE fondo_id = ? AND tipo = 'COBERTURA_APLICADA'",
                c.fondo());
    }
}
