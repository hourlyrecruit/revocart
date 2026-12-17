package com.revocart.reporting.service;

import com.revocart.reporting.config.ReportingProperties;
import com.revocart.reporting.dto.AnalyticsDtos.*;
import com.revocart.reporting.exception.ReportingException;
import com.revocart.reporting.repository.AnalyticsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

/** Validates the date window (default: last N days, max one year) and delegates to the read repository. */
@Service
@Transactional(readOnly = true)
public class AnalyticsService {

    private final AnalyticsRepository repository;
    private final ReportingProperties properties;
    private final Clock clock;
    private final ZoneId zone;

    public AnalyticsService(AnalyticsRepository repository, ReportingProperties properties,
                            Clock reportingClock, ZoneId reportZoneId) {
        this.repository = repository;
        this.properties = properties;
        this.clock = reportingClock;
        this.zone = reportZoneId;
    }

    public LocalDate today() {
        return LocalDate.now(clock.withZone(zone));
    }

    /** Resolves optional bounds into a validated [from, to] window. */
    public LocalDate[] resolveRange(LocalDate from, LocalDate to) {
        LocalDate end = to != null ? to : today();
        LocalDate start = from != null ? from : end.minusDays(properties.getDefaultRangeDays() - 1L);
        if (start.isAfter(end)) {
            throw ReportingException.badRequest("INVALID_DATE_RANGE", "fromDate must not be after toDate.");
        }
        if (start.plusDays(properties.getMaxRangeDays()).isBefore(end)) {
            throw ReportingException.badRequest("DATE_RANGE_TOO_LARGE",
                    "Date range must not exceed " + properties.getMaxRangeDays() + " days.");
        }
        return new LocalDate[]{start, end};
    }

    public SalesSummaryResponse sales(LocalDate from, LocalDate to, String currency) {
        LocalDate[] r = resolveRange(from, to);
        return repository.sales(r[0], r[1], normalizeCurrency(currency));
    }

    public InventorySummaryResponse inventory(LocalDate from, LocalDate to) {
        LocalDate[] r = resolveRange(from, to);
        return repository.inventory(r[0], r[1], properties.getLowStockThreshold());
    }

    public RepairSummaryResponse repairs(LocalDate from, LocalDate to) {
        LocalDate[] r = resolveRange(from, to);
        return repository.repairs(r[0], r[1]);
    }

    public SupportSummaryResponse support(LocalDate from, LocalDate to) {
        LocalDate[] r = resolveRange(from, to);
        return repository.support(r[0], r[1]);
    }

    public PartnerSettlementSummaryResponse partnerSettlement(UUID partnerId) {
        return repository.partnerSettlement(partnerId).orElseThrow(() ->
                ReportingException.notFound("PARTNER_NOT_FOUND", "No settlement data for partner " + partnerId + "."));
    }

    public String normalizeCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            return properties.getDefaultCurrency();
        }
        if (currency.length() != 3) {
            throw ReportingException.badRequest("INVALID_CURRENCY", "currency must be a 3-letter ISO code.");
        }
        return currency.toUpperCase();
    }
}
