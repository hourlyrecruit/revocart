package com.revocart.reporting.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Reporting-specific settings. Every value has a code default, so nothing has to be added to
 * application.yml; override with e.g. REVOCART_REPORTING_REPORT_ZONE or in application-local.yml.
 */
@Component
@ConfigurationProperties(prefix = "revocart.reporting")
public class ReportingProperties {

    /** Business-day zone used to bucket events into report_date. */
    private String reportZone = "Asia/Kolkata";
    private String defaultCurrency = "INR";
    private int defaultRangeDays = 30;
    private int maxRangeDays = 366;
    private int lowStockThreshold = 5;
    private int maxExportRows = 100_000;
    private String consumerGroup = "revocart-reporting-service";
    private String storageRegion = "us-east-1";
    private Duration presignedUrlTtl = Duration.ofMinutes(15);
    private Duration exportRetention = Duration.ofDays(7);
    private int workerBatchSize = 5;

    public String getReportZone() { return reportZone; }
    public void setReportZone(String reportZone) { this.reportZone = reportZone; }
    public String getDefaultCurrency() { return defaultCurrency; }
    public void setDefaultCurrency(String defaultCurrency) { this.defaultCurrency = defaultCurrency; }
    public int getDefaultRangeDays() { return defaultRangeDays; }
    public void setDefaultRangeDays(int defaultRangeDays) { this.defaultRangeDays = defaultRangeDays; }
    public int getMaxRangeDays() { return maxRangeDays; }
    public void setMaxRangeDays(int maxRangeDays) { this.maxRangeDays = maxRangeDays; }
    public int getLowStockThreshold() { return lowStockThreshold; }
    public void setLowStockThreshold(int lowStockThreshold) { this.lowStockThreshold = lowStockThreshold; }
    public int getMaxExportRows() { return maxExportRows; }
    public void setMaxExportRows(int maxExportRows) { this.maxExportRows = maxExportRows; }
    public String getConsumerGroup() { return consumerGroup; }
    public void setConsumerGroup(String consumerGroup) { this.consumerGroup = consumerGroup; }
    public String getStorageRegion() { return storageRegion; }
    public void setStorageRegion(String storageRegion) { this.storageRegion = storageRegion; }
    public Duration getPresignedUrlTtl() { return presignedUrlTtl; }
    public void setPresignedUrlTtl(Duration presignedUrlTtl) { this.presignedUrlTtl = presignedUrlTtl; }
    public Duration getExportRetention() { return exportRetention; }
    public void setExportRetention(Duration exportRetention) { this.exportRetention = exportRetention; }
    public int getWorkerBatchSize() { return workerBatchSize; }
    public void setWorkerBatchSize(int workerBatchSize) { this.workerBatchSize = workerBatchSize; }
}
