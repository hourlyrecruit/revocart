package com.revocart.reporting.service;

import com.revocart.reporting.config.ReportingProperties;
import com.revocart.reporting.entity.GeneratedReportJob;
import com.revocart.reporting.entity.ReportDefinition;
import com.revocart.reporting.entity.ReportJobStatus;
import com.revocart.reporting.repository.GeneratedReportJobRepository;
import com.revocart.reporting.repository.ReportDefinitionRepository;
import com.revocart.reporting.storage.ReportStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Polls REQUESTED jobs, claims each atomically (so two instances never generate the same job),
 * writes the CSV to a temp file, uploads it and marks the job COMPLETED or FAILED.
 * Deliberately not transactional as a whole: the long export must not hold a DB transaction.
 */
@Component
@ConditionalOnProperty(prefix = "revocart.reporting.worker", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ReportJobWorker {

    private static final Logger log = LoggerFactory.getLogger(ReportJobWorker.class);

    private final GeneratedReportJobRepository jobRepository;
    private final ReportDefinitionRepository definitionRepository;
    private final ReportJobStateService stateService;
    private final ReportDataService dataService;
    private final ReportStorage storage;
    private final ReportingProperties properties;
    private final Clock clock;

    public ReportJobWorker(GeneratedReportJobRepository jobRepository, ReportDefinitionRepository definitionRepository,
                           ReportJobStateService stateService, ReportDataService dataService, ReportStorage storage,
                           ReportingProperties properties, Clock reportingClock) {
        this.jobRepository = jobRepository;
        this.definitionRepository = definitionRepository;
        this.stateService = stateService;
        this.dataService = dataService;
        this.storage = storage;
        this.properties = properties;
        this.clock = reportingClock;
    }

    @Scheduled(fixedDelayString = "${revocart.reporting.worker.poll-interval-ms:5000}")
    public void pollOnce() {
        List<GeneratedReportJob> queued = jobRepository.findByStatusOrderByRequestedAtAsc(
                ReportJobStatus.REQUESTED, PageRequest.of(0, properties.getWorkerBatchSize()));
        for (GeneratedReportJob candidate : queued) {
            if (stateService.claim(candidate.getId())) {
                generate(candidate.getId());
            }
        }
    }

    void generate(UUID jobId) {
        Path temp = null;
        try {
            GeneratedReportJob job = jobRepository.findById(jobId).orElseThrow();
            ReportDefinition definition = definitionRepository.findById(job.getDefinitionId()).orElseThrow();
            ReportDataService.Table table = dataService.build(definition.getReportCode(), job.getFilterParams());

            temp = Files.createTempFile("revocart-report-", ".csv");
            writeCsv(temp, table);

            ZonedDateTime now = clock.instant().atZone(java.time.ZoneOffset.UTC);
            String key = "reports/%s/%04d/%02d/%s.csv".formatted(definition.getReportCode().toLowerCase(),
                    now.getYear(), now.getMonthValue(), jobId);
            storage.put(key, temp, "text/csv");
            stateService.complete(jobId, definition.getReportCode(), key);
            log.info("Report job {} ({}) completed: {} rows", jobId, definition.getReportCode(), table.rows().size());
        } catch (Exception ex) {
            log.error("Report job {} failed", jobId, ex);
            try {
                stateService.fail(jobId, ex.getClass().getSimpleName() + ": " + ex.getMessage());
            } catch (Exception inner) {
                log.error("Could not mark report job {} as FAILED", jobId, inner);
            }
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // temp dir cleanup is best-effort
                }
            }
        }
    }

    private static void writeCsv(Path file, ReportDataService.Table table) throws IOException {
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            CsvWriter csv = new CsvWriter(writer);
            csv.writeRow(table.headers());
            for (List<Object> row : table.rows()) {
                csv.writeRow(row);
            }
        }
    }
}
