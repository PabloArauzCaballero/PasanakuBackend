package bo.aportaya.grupos.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Una votacion como la ve el backoffice para decidir si la frena (CU-63, condicion 195). */
public record VotacionParaFrenar(
        UUID acuerdoId,
        UUID grupoId,
        String grupoCodigo,
        String grupoNombre,
        TipoDeAcuerdo tipo,
        String estado,
        String descripcion,
        UUID propuestoPor,
        int votos,
        OffsetDateTime abiertaEn,
        OffsetDateTime cierraEn,
        Optional<Freno> freno) {

    /** Quien la freno, cuando y por que. Se escribe una vez y no se corrige. */
    public record Freno(String motivo, UUID frenadoPor, OffsetDateTime frenadoEn) {}
}
