package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.EntradaCotizacion;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/** Lo que hace que dos pedidos de cotizacion sean EL MISMO (R-TAR-23): si algo de esto cambia, es otra cotizacion. */
final class HuellaDeCotizacion {

    private HuellaDeCotizacion() {}

    static String de(EntradaCotizacion e) {
        String pedido = String.join(
                "|",
                "cotizacion-v1",
                e.codigoTarifario(),
                e.hechoGenerador(),
                e.referenciaTipo(),
                e.referenciaId().toString(),
                e.montoBase().monto().stripTrailingZeros().toPlainString(),
                e.montoBase().moneda().name(),
                e.grupoId().map(UUID::toString).orElse(""));
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(pedido.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException sinSha256) {
            throw new IllegalStateException(sinSha256);
        }
    }
}
