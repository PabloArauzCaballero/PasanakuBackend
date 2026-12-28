package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario.EntradaPublicacion;
import bo.aportaya.tarifas.dominio.EntradaEnVigencia;
import bo.aportaya.tarifas.infraestructura.CambioTarifarioRepositorio;
import bo.aportaya.tarifas.infraestructura.CambioTarifarioRepositorio.Tarifario;
import org.jooq.DSLContext;

/** CU-34 · lo que se le exige a una version nueva, al proponerla y otra vez al publicarla. */
final class ReglasDePublicacion {

    private final CambioTarifarioRepositorio tarifarios;

    ReglasDePublicacion(CambioTarifarioRepositorio tarifarios) {
        this.tarifarios = tarifarios;
    }

    /** La version base, si la nueva se puede publicar desde ella. Toma el candado del codigo del tarifario. */
    Tarifario validar(DSLContext dsl, EntradaPublicacion entrada) {
        var base = tarifarios
                .ver(dsl, entrada.tarifarioBaseId())
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(34, 2), "Ese tarifario no existe."));

        // AP-CU34-07 (contract 5.2.0): one successor per base. Without this, a second publish from the same base
        // hits uq_tarifario_version_codigo as a constraint error instead of a business rule. The lock per code
        // serializes two publishes with different keys; the unique index stays as the net below.
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "tarifario-codigo:" + base.codigo());
        var posterior = tarifarios.posteriorA(dsl, base.codigo(), base.version());
        if (posterior.isPresent()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(34, 7),
                    "Ya existe la version " + posterior.get().version() + " ("
                            + posterior.get().estado() + ") de este tarifario: se publica desde la ultima.");
        }

        // Regla 91.1.2: el delta estimado esta en la moneda del tarifario base, que es la que hereda la version
        // nueva. La moneda de la entrada es opcional; si llega y es otra, se rechaza ANTES de escribir: guardar
        // un delta en USD como si fuera de un tarifario en BOB es un numero que miente.
        if (entrada.moneda() != null && !entrada.moneda().equals(base.monedaBase())) {
            throw new MonedaQueNoCoincide(
                    "moneda",
                    "La moneda del delta (" + entrada.moneda() + ") no es la del tarifario base (" + base.monedaBase()
                            + ").");
        }

        // AP-CU34-03 · R-LIC-03: toda politica vigente tiene acta de aprobacion.
        // Un tarifario sin acta es un precio que alguien puso solo.
        if (entrada.actaComite() == null || entrada.actaComite().isBlank()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(34, 3), "No se publica un tarifario sin acta de aprobacion del comite.");
        }

        // R-TAR-08: un preaviso de cero dias no avisa. El minimo en dias no esta definido: lo decide el dueno.
        if (EntradaEnVigencia.exigePreaviso(entrada.tipoCambio()) && entrada.diasPreaviso() <= 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(34, 1), "Un incremento o un concepto nuevo lleva al menos un dia de preaviso.");
        }
        return base;
    }
}
