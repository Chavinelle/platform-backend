package platform.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.configs.AppClock;
import platform.dto.response.PlatformStats;
import platform.dto.response.PlatformStats.*;
import platform.enums.ApplicationStatus;
import platform.enums.CompanyStatus;
import platform.enums.JobStatus;
import platform.enums.UserStatus;
import platform.exception.BusinessException;
import platform.repositories.PlatformStatsRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Statistiques globales de la plateforme pour le super administrateur (M11).
 * <ul>
 *   <li>Même période que le tableau de bord recruteur : 90 derniers jours par défaut, 366 jours au maximum,
 *       regroupement par jour, semaine ou mois selon la durée.</li>
 *   <li>Comptes : hors super administrateurs et comptes dont les données ont été effacées (11.8) ; un candidat ajouté
 *       à la main par un recruteur a un compte (non activé tant qu'il n'a pas confirmé son adresse).</li>
 *   <li>Offres : hors modèles d'offre. Une offre « en ligne » est une offre que les visiteurs voient
 *       ({@link PublicJobVisibility}) : une offre retirée par la modération, expirée ou dont l'entreprise n'est plus
 *       validée n'en fait pas partie, même si son statut reste « publiée ».</li>
 *   <li>Aucune évaluation (RG10) ni donnée personnelle n'est lue.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class PlatformStatsService {

    static final String CANDIDATE = "CANDIDAT";

    private final PlatformStatsRepository stats;
    private final AppClock clock;

    @Transactional(readOnly = true)
    public PlatformStats compute(LocalDate fromParam, LocalDate toParam) {
        LocalDate to = toParam == null ? clock.today() : toParam;
        LocalDate from = fromParam == null ? to.minusDays(RecruitmentStatsService.DEFAULT_DAYS - 1) : fromParam;
        if (from.isAfter(to)) throw new BusinessException("La date de début doit précéder la date de fin");
        if (ChronoUnit.DAYS.between(from, to) + 1 > RecruitmentStatsService.MAX_DAYS) {
            throw new BusinessException("Période trop longue (" + RecruitmentStatsService.MAX_DAYS + " jours maximum)");
        }
        String granularity = RecruitmentStatsService.granularity(from, to);
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();

        // ---- comptes (état actuel) ----
        long candidates = 0, members = 0, suspended = 0, notActivated = 0;
        for (Object[] r : stats.accountsByRoleAndStatus()) {
            long n = (Long) r[3];
            if (CANDIDATE.equals(r[0])) candidates += n; else members += n;
            if (r[1] == UserStatus.SUSPENDU) suspended += n;
            if (!Boolean.TRUE.equals(r[2])) notActivated += n;
        }

        // ---- inscriptions et candidatures de la période ----
        List<Object[]> signups = stats.signups(start, end);
        long newCandidates = signups.stream().filter(r -> CANDIDATE.equals(r[0])).count();
        Map<LocalDate, Long> signupsByBucket = new HashMap<>();
        for (Object[] r : signups) {
            signupsByBucket.merge(RecruitmentStatsService.bucketStart(((LocalDateTime) r[1]).toLocalDate(), granularity), 1L, Long::sum);
        }
        List<Object[]> applications = stats.applications(start, end);
        Map<LocalDate, Long> applicationsByBucket = new HashMap<>();
        Map<ApplicationStatus, Long> byStatus = new EnumMap<>(ApplicationStatus.class);
        for (Object[] r : applications) {
            byStatus.merge((ApplicationStatus) r[0], 1L, Long::sum);
            applicationsByBucket.merge(RecruitmentStatsService.bucketStart(((LocalDateTime) r[1]).toLocalDate(), granularity), 1L, Long::sum);
        }
        List<Bucket> timeline = new ArrayList<>();
        for (LocalDate d = RecruitmentStatsService.bucketStart(from, granularity); !d.isAfter(to);
             d = RecruitmentStatsService.next(d, granularity)) {
            timeline.add(new Bucket(d, signupsByBucket.getOrDefault(d, 0L), applicationsByBucket.getOrDefault(d, 0L)));
        }

        // ---- entreprises (état actuel) ----
        Map<CompanyStatus, Long> companies = new EnumMap<>(CompanyStatus.class);
        for (Object[] r : stats.companiesByStatus()) companies.put((CompanyStatus) r[0], (Long) r[1]);

        // ---- offres ----
        Map<JobStatus, Long> jobs = new EnumMap<>(JobStatus.class);
        for (Object[] r : stats.jobsByStatus()) jobs.put((JobStatus) r[0], (Long) r[1]);
        List<SectorCount> sectors = stats.onlineBySector(clock.now(), clock.today()).stream()
                .map(r -> new SectorCount(r[0] == null ? "" : ((String) r[0]).trim(), (Long) r[1]))
                .sorted(Comparator.comparingLong(SectorCount::jobs).reversed().thenComparing(SectorCount::sector))
                .toList();

        return new PlatformStats(
                new Period(from, to, granularity),
                new Accounts(candidates + members, candidates, members, suspended, notActivated, newCandidates, signups.size() - newCandidates),
                new Companies(companies.values().stream().mapToLong(Long::longValue).sum(),
                        companies.getOrDefault(CompanyStatus.VALIDEE, 0L), companies.getOrDefault(CompanyStatus.EN_ATTENTE, 0L),
                        companies.getOrDefault(CompanyStatus.REFUSEE, 0L), companies.getOrDefault(CompanyStatus.SUSPENDUE, 0L),
                        stats.newCompanies(start, end)),
                new Jobs(sectors.stream().mapToLong(SectorCount::jobs).sum(), stats.publishedJobs(start, end),
                        Arrays.stream(JobStatus.values()).map(s -> new JobStatusCount(s, jobs.getOrDefault(s, 0L))).toList()),
                new Applications(applications.size(), stats.hires(start, end),
                        Arrays.stream(ApplicationStatus.values()).map(s -> new StatusCount(s, byStatus.getOrDefault(s, 0L))).toList()),
                new Reports(stats.reportsReceived(start, end), stats.openReports()),
                timeline, sectors);
    }
}
