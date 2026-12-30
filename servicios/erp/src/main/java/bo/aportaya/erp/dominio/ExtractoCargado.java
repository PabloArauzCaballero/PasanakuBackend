package bo.aportaya.erp.dominio;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Lo que la pantalla de la empresa lee o registra. */
public record ExtractoCargado(
        UUID id, String moneda, LocalDate desde, LocalDate hasta, int lineas, OffsetDateTime cargadoEn) {}
