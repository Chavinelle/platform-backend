package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.response.RecruitmentStats;
import platform.dto.response.RecruitmentStats.*;
import platform.entities.Job;
import platform.entities.PipelineStage;
import platform.enums.ApplicationSource;
import platform.enums.ApplicationStatus;
import platform.enums.JobStatus;
import platform.exception.BusinessException;
import platform.repositories.JobRepository;
import platform.repositories.PipelineStageRepository;
import platform.repositories.RecruitmentStatsRepository;
import platform.security.Actor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Indicateurs de recrutement (9.1 agrégations, 9.2 délai d'embauche et taux de conversion).
 * <ul>
 *   <li>Périmètre : les offres de l'entreprise ; un manager ne voit que celles qui lui sont assignées.</li>
 *   <li>Période par défaut : les 90 derniers jours ; 366 jours au maximum.</li>
 *   <li>Candidatures comptées : reçues sur la période. Délai d'embauche : embauches prononcées sur la période.</li>
 *   <li>Aucune donnée d'évaluation (RG10) n'entre dans ces indicateurs.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class RecruitmentStatsService {

    static final int DEFAULT_DAYS = 90;
    static final int MAX_DAYS = 366;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final Set<ApplicationStatus> EXAMINED = EnumSet.of(ApplicationStatus.EN_COURS, ApplicationStatus.EMBAUCHEE);

    private final RecruitmentStatsRepository stats;
    private final JobRepository jobRepository;
    private final PipelineStageRepository stageRepository;
    private final RecruiterApplicationService applications;
    private final AppClock clock;

    private record Row(Long id, Long jobId, ApplicationStatus status, ApplicationSource source, Long stageId,
                       LocalDateTime appliedAt) {}

    @Transactional(readOnly = true)
    public RecruitmentStats compute(Actor actor, LocalDate fromParam, LocalDate toParam, Long jobId) {
        LocalDate to = toParam == null ? clock.today() : toParam;
        LocalDate from = fromParam == null ? to.minusDays(DEFAULT_DAYS - 1) : fromParam;
        if (from.isAfter(to)) throw new BusinessException("La date de début doit précéder la date de fin");
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
            throw new BusinessException("Période trop longue (" + MAX_DAYS + " jours maximum)");
        }

        // ---- offres du périmètre ----
        List<Job> jobs;
        if (jobId != null) {
            jobs = List.of(applications.findJob(actor, jobId));       // 404 / 403 si hors périmètre
        } else {
            jobs = jobRepository.findByCompanyId(actor.companyId()).stream()
                    .filter(j -> RecruiterApplicationService.visibleTo(actor, j))
                    .toList();
        }
        Map<Long, Job> jobsById = jobs.stream().collect(Collectors.toMap(Job::getId, Function.identity()));
        String granularity = granularity(from, to);
        Period period = new Period(from, to, granularity, jobId, jobId == null ? null : jobs.get(0).getTitle());
        long published = jobs.stream().filter(j -> j.getStatus() == JobStatus.PUBLIEE).count();
        if (jobs.isEmpty()) {
            return empty(period, from, to, granularity);
        }

        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();
        Set<Long> ids = jobsById.keySet();
        List<Row> rows = stats.applications(ids, start, end).stream()
                .map(r -> new Row((Long) r[0], (Long) r[1], (ApplicationStatus) r[2], (ApplicationSource) r[3],
                        (Long) r[4], (LocalDateTime) r[5]))
                .toList();

        // ---- historique : statuts et étapes atteints ----
        Map<Long, Set<ApplicationStatus>> statusesReached = new HashMap<>();
        Map<Long, Set<String>> stagesReached = new HashMap<>();
        for (Object[] h : stats.history(ids, start, end)) {
            Long appId = (Long) h[0];
            if (h[1] != null) statusesReached.computeIfAbsent(appId, k -> EnumSet.noneOf(ApplicationStatus.class)).add((ApplicationStatus) h[1]);
            if (h[2] != null) stagesReached.computeIfAbsent(appId, k -> new HashSet<>()).add((String) h[2]);
        }

        Map<ApplicationStatus, Long> byStatus = rows.stream().collect(Collectors.groupingBy(Row::status, Collectors.counting()));
        Totals totals = new Totals(rows.size(),
                byStatus.getOrDefault(ApplicationStatus.RECUE, 0L) + byStatus.getOrDefault(ApplicationStatus.EN_COURS, 0L),
                byStatus.getOrDefault(ApplicationStatus.EMBAUCHEE, 0L),
                byStatus.getOrDefault(ApplicationStatus.REJETEE, 0L),
                byStatus.getOrDefault(ApplicationStatus.RETIREE, 0L),
                published);

        List<StatusCount> statusCounts = Arrays.stream(ApplicationStatus.values())
                .map(s -> new StatusCount(s, byStatus.getOrDefault(s, 0L))).toList();

        List<SourceCount> sources = rows.stream().collect(Collectors.groupingBy(Row::source, Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<ApplicationSource, Long>comparingByValue().reversed())
                .map(e -> new SourceCount(e.getKey(), e.getValue())).toList();

        List<JobCount> byJob = rows.stream().collect(Collectors.groupingBy(Row::jobId)).entrySet().stream()
                .map(e -> new JobCount(e.getKey(), jobsById.get(e.getKey()).getTitle(), e.getValue().size(),
                        e.getValue().stream().filter(r -> r.status() == ApplicationStatus.EMBAUCHEE).count()))
                .sorted(Comparator.comparingLong(JobCount::applications).reversed().thenComparing(JobCount::title))
                .toList();

        List<StageCount> byStage = jobId == null ? List.of() : stages(jobId, rows, stagesReached);

        // ---- entonnoir (9.2) : étapes emboîtées, une candidature compte si elle a atteint l'étape ou est allée plus loin ----
        Set<Long> interviewed = new HashSet<>(stats.interviewed(ids, start, end));
        long received = rows.size(), examined = 0, withInterview = 0, hired = 0;
        for (Row r : rows) {
            Set<ApplicationStatus> reached = statusesReached.getOrDefault(r.id(), Set.of());
            boolean isHired = r.status() == ApplicationStatus.EMBAUCHEE || reached.contains(ApplicationStatus.EMBAUCHEE);
            boolean hadInterview = isHired || interviewed.contains(r.id());
            boolean wasExamined = hadInterview || EXAMINED.contains(r.status()) || !Collections.disjoint(reached, EXAMINED);
            if (wasExamined) examined++;
            if (hadInterview) withInterview++;
            if (isHired) hired++;
        }
        List<ConversionStep> conversion = List.of(
                step("RECUES", "Candidatures reçues", received, received, received),
                step("EXAMINEES", "Passées en examen", examined, received, received),
                step("ENTRETIEN", "Arrivées en entretien", withInterview, received, examined),
                step("EMBAUCHEES", "Embauchées", hired, received, withInterview));

        return new RecruitmentStats(period, totals, statusCounts, sources, byJob, byStage,
                timeline(rows, from, to, granularity), timeToHire(ids, start, end), conversion);
    }

    // =================== Calculs ===================

    private List<StageCount> stages(Long jobId, List<Row> rows, Map<Long, Set<String>> stagesReached) {
        List<PipelineStage> pipeline = stageRepository.findByJobIdOrderBySortOrderAsc(jobId);
        return pipeline.stream().map(s -> {
            long current = rows.stream().filter(r -> s.getId().equals(r.stageId())).count();
            long reached = rows.stream().filter(r -> s.getId().equals(r.stageId())
                    || stagesReached.getOrDefault(r.id(), Set.of()).contains(s.getName())).count();
            return new StageCount(s.getId(), s.getName(), s.getKind(), current, reached);
        }).toList();
    }

    /** Délai d'embauche des embauches prononcées sur la période (une seule par candidature : la première). */
    private TimeToHire timeToHire(Set<Long> jobIds, LocalDateTime start, LocalDateTime end) {
        Map<Long, Long> daysByApp = new LinkedHashMap<>();
        for (Object[] h : stats.hires(jobIds, start, end)) {
            daysByApp.putIfAbsent((Long) h[0],
                    Math.max(0, ChronoUnit.DAYS.between(((LocalDateTime) h[1]).toLocalDate(), ((LocalDateTime) h[2]).toLocalDate())));
        }
        if (daysByApp.isEmpty()) return new TimeToHire(0, null, null, null, null);
        List<Long> days = daysByApp.values().stream().sorted().toList();
        BigDecimal avg = BigDecimal.valueOf(days.stream().mapToLong(Long::longValue).sum())
                .divide(BigDecimal.valueOf(days.size()), 1, RoundingMode.HALF_UP);
        int n = days.size();
        BigDecimal median = n % 2 == 1 ? BigDecimal.valueOf(days.get(n / 2))
                : BigDecimal.valueOf(days.get(n / 2 - 1) + days.get(n / 2)).divide(BigDecimal.valueOf(2), 1, RoundingMode.HALF_UP);
        return new TimeToHire(n, avg, median, days.get(0), days.get(n - 1));
    }

    /** Toutes les tranches de la période (zéros compris), pour un graphique sans trou. */
    private static List<Bucket> timeline(List<Row> rows, LocalDate from, LocalDate to, String granularity) {
        Map<LocalDate, Long> counts = rows.stream()
                .collect(Collectors.groupingBy(r -> bucketStart(r.appliedAt().toLocalDate(), granularity), Collectors.counting()));
        List<Bucket> buckets = new ArrayList<>();
        for (LocalDate d = bucketStart(from, granularity); !d.isAfter(to); d = next(d, granularity)) {
            buckets.add(new Bucket(d, counts.getOrDefault(d, 0L)));
        }
        return buckets;
    }

    static String granularity(LocalDate from, LocalDate to) {
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        return days <= 31 ? "DAY" : days <= 183 ? "WEEK" : "MONTH";
    }

    static LocalDate bucketStart(LocalDate d, String granularity) {
        return switch (granularity) {
            case "DAY" -> d;
            case "WEEK" -> d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            default -> d.withDayOfMonth(1);
        };
    }

    private static LocalDate next(LocalDate d, String granularity) {
        return switch (granularity) {
            case "DAY" -> d.plusDays(1);
            case "WEEK" -> d.plusWeeks(1);
            default -> d.plusMonths(1);
        };
    }

    private static ConversionStep step(String key, String label, long count, long total, long previous) {
        return new ConversionStep(key, label, count, percent(count, total), percent(count, previous));
    }

    private static BigDecimal percent(long part, long whole) {
        return whole == 0 ? null : BigDecimal.valueOf(part).multiply(HUNDRED).divide(BigDecimal.valueOf(whole), 1, RoundingMode.HALF_UP);
    }

    private RecruitmentStats empty(Period period, LocalDate from, LocalDate to, String granularity) {
        return new RecruitmentStats(period, new Totals(0, 0, 0, 0, 0, 0),
                Arrays.stream(ApplicationStatus.values()).map(s -> new StatusCount(s, 0)).toList(),
                List.of(), List.of(), List.of(), timeline(List.of(), from, to, granularity),
                new TimeToHire(0, null, null, null, null),
                List.of(step("RECUES", "Candidatures reçues", 0, 0, 0), step("EXAMINEES", "Passées en examen", 0, 0, 0),
                        step("ENTRETIEN", "Arrivées en entretien", 0, 0, 0), step("EMBAUCHEES", "Embauchées", 0, 0, 0)));
    }
}
