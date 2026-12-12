package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoRepositorio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * D34 · la billetera del fondo del grupo ({@code FONDO_GRUPO}). Nace ACTIVA y sin politica (como la del grupo: no tiene
 * retiros directos, R-GRP-04); el numero es determinista por grupo y moneda, asi que un reintento propone el mismo. Se abre
 * en la misma transaccion del cobro, de forma idempotente (R-BIL-04: una por grupo y moneda).
 */
final class AperturaDelFondoDelGrupo {

    private AperturaDelFondoDelGrupo() {}

    static void siFalta(
            DSLContext dsl,
            DestinoRepositorio destinos,
            CuentaBilleteraRepositorio cuentas,
            Outbox outbox,
            Reloj reloj,
            UUID grupoId,
            Moneda moneda,
            UUID correlationId) {
        if (destinos.cuentaDelFondoDelGrupoEn(dsl, grupoId, moneda.name()).isPresent()) {
            return;
        }
        String sinGuiones = grupoId.toString().replace("-", "");
        String numero = "FGR-" + moneda.name() + "-" + sinGuiones.substring(sinGuiones.length() - 12);
        UUID id = UUID.randomUUID();
        boolean abierta = cuentas.abrir(
                dsl,
                new CuentaBilleteraRepositorio.Apertura(
                        id,
                        numero,
                        "FONDO_GRUPO",
                        grupoId,
                        moneda,
                        "ACTIVA",
                        "ESTANDAR",
                        java.util.Optional.empty(),
                        reloj.ahora().atOffset(ZoneOffset.UTC)));
        if (abierta) {
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "nucleo_financiero.billetera_abierta",
                            "cuenta_billetera",
                            id,
                            Map.of(
                                    "cuentaId",
                                    id.toString(),
                                    "tipo",
                                    "FONDO_GRUPO",
                                    "titularId",
                                    grupoId.toString(),
                                    "moneda",
                                    moneda.name(),
                                    "estado",
                                    "ACTIVA",
                                    "nivelDebidaDiligencia",
                                    "ESTANDAR"),
                            correlationId));
        }
    }
}
