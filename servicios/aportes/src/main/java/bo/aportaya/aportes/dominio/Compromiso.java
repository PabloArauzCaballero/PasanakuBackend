package bo.aportaya.aportes.dominio;

import java.math.BigDecimal;

/**
 * Lo que una persona debe y le falta aportar en una moneda, sumado sobre sus grupos.
 *
 * @param abiertas cuantas obligaciones siguen sin saldar en esa moneda
 */
public record Compromiso(String moneda, BigDecimal deudaVigente, BigDecimal porAportar, int abiertas) {}
