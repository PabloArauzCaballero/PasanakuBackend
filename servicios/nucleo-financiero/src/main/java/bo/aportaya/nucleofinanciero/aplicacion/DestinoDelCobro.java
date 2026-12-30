package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.DestinoRepositorio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Adónde va un aporte cobrado. D34 (Pablo, 2026-12-10; ADR-056 R2): el recargo por mora cobrado NUNCA es de la empresa ni
 * de una cuenta de sistema. Va a la billetera del FONDO DE ESE GRUPO; si el fondo no alcanzó a cubrir la cuota y alguien
 * esperó, va a quien esperó (el pozo del grupo, de donde sale la entrega). Un evento sin {@code tipo} (anterior al campo)
 * va al grupo, como siempre: así conviven el productor viejo y el nuevo durante el despliegue.
 */
enum DestinoDelCobro {
    GRUPO("SALDO_GRUPOS", "El grupo", "La billetera del grupo", "APORTE_A_GRUPO", "Aporte cobrado, pago "),
    /** El nombre viaja en {@code aporte_aplicado.destino}: garantia lo lee para anotar el ingreso en su fondo. */
    FONDO_GARANTIA(
            // La misma cuenta lógica que usa garantia para sus coberturas.
            "FONDO_DE_GARANTIA",
            "El fondo del grupo",
            "La billetera del fondo del grupo",
            "RECARGO_MORA",
            "Recargo por mora cobrado al fondo del grupo, pago "),
    /** El fondo no alcanzó: el recargo es de quien esperó, que cobra de la billetera del grupo. */
    QUIEN_ESPERO(
            "SALDO_GRUPOS",
            "El grupo",
            "La billetera del grupo",
            "RECARGO_MORA",
            "Recargo por mora cobrado a quien espero, pago "),
    /**
     * ADR-056 · el moroso repone lo que el fondo cubrio por el: entra a la billetera del fondo DE ESE GRUPO y cancela la
     * cuenta por cobrar. Nombre propio en {@code destino}: garantia no lo cuenta como recargo.
     */
    FONDO_REPOSICION(
            "CUENTA_POR_COBRAR_AL_MOROSO",
            "El fondo del grupo",
            "La billetera del fondo del grupo",
            "APORTE_A_GRUPO",
            "Reposicion de la cuota cubierta, pago "),
    /** ADR-056 A1 · el aporte al fondo, cobrado como concepto aparte: pasivo con quien lo puso. */
    FONDO_APORTE(
            "FONDO_DEL_GRUPO",
            "El fondo del grupo",
            "La billetera del fondo del grupo",
            "APORTE_A_GRUPO",
            "Aporte al fondo del grupo, pago ");

    /** El tipo de obligación que NO es un aporte común. */
    static final String RECARGO_MORA = "RECARGO_MORA";

    final String cuentaLogica;
    final String quien;
    final String billetera;
    final String tipoTransaccion;
    final String glosa;

    DestinoDelCobro(String cuentaLogica, String quien, String billetera, String tipoTransaccion, String glosa) {
        this.cuentaLogica = cuentaLogica;
        this.quien = quien;
        this.billetera = billetera;
        this.tipoTransaccion = tipoTransaccion;
        this.glosa = glosa;
    }

    static final String REPOSICION_COBERTURA = "REPOSICION_COBERTURA";

    static DestinoDelCobro de(Optional<String> tipoDeObligacion, Optional<Boolean> fondoNoAlcanzo, boolean modeloA) {
        // Con el modelo A apagado estos dos tipos se cobran como siempre: garantia no los anotaria.
        if (modeloA && tipoDeObligacion.filter(REPOSICION_COBERTURA::equals).isPresent()) {
            return FONDO_REPOSICION;
        }
        if (modeloA && tipoDeObligacion.filter("APORTE_FONDO_GARANTIA"::equals).isPresent()) {
            return FONDO_APORTE;
        }
        if (tipoDeObligacion.filter(RECARGO_MORA::equals).isEmpty()) {
            return GRUPO;
        }
        return fondoNoAlcanzo.orElse(false) ? QUIEN_ESPERO : FONDO_GARANTIA;
    }

    /** Entra a la billetera del fondo del grupo, que se abre si todavia no existe. */
    boolean esDelFondo() {
        return this == FONDO_GARANTIA || this == FONDO_REPOSICION || this == FONDO_APORTE;
    }

    /** La billetera que recibe, en esa moneda: la del grupo, o la del fondo DE ESE GRUPO (una por grupo y moneda). */
    Optional<UUID> cuenta(DSLContext dsl, DestinoRepositorio destinos, UUID grupoId, Moneda m) {
        return esDelFondo()
                ? destinos.cuentaDelFondoDelGrupoEn(dsl, grupoId, m.name())
                : destinos.cuentaDeGrupoEn(dsl, grupoId, m.name());
    }
}
