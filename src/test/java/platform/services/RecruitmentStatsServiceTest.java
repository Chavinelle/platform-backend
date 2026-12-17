package platform.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import platform.configs.AppClock;
import platform.dto.response.RecruitmentStats;
import platform.dto.response.RecruitmentStats.ConversionStep;
import platform.entities.Job;
import platform.entities.User;
import platform.enums.ApplicationSource;
import platform.enums.ApplicationStatus;
import platform.enums.JobStatus;
import platform.exception.BusinessException;
import platform.repositories.JobRepository;
import platform.repositories.PipelineStageRepository;
import platform.repositories.RecruitmentStatsRepository;
import platform.security.Actor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Indicateurs de recrutement (9.1, 9.2), calculés sur des données aux chiffres connus. */
@ExtendWith(MockitoExtension.class)
class RecruitmentStatsServiceTest {

    @Mock RecruitmentStatsRepository stats;
    @Mock JobRepository jobRepository;
    @Mock PipelineStageRepository stageRepository;
    @Mock RecruiterApplicationService applications;

    private RecruitmentStatsService service;
    private final Actor admin = new Actor(1L, 7L, "ADMIN_ENTREPRISE");
    private final LocalDate from = LocalDate.of(2026, 1, 1);
    private final LocalDate to = LocalDate.of(2026, 1, 10);
    private Job job;

    @BeforeEach
    void setUp() {
        service = new RecruitmentStatsService(stats, jobRepository, stageRepository, applications, new AppClock("UTC"));
        User creator = new User();
        creator.setId(1L);
        job = new Job();
        job.setId(100L);
        job.setTitle("Développeur Java");
        job.setStatus(JobStatus.PUBLIEE);
        job.setCreatedBy(creator);
    }

    private static Object[] app(long id, ApplicationStatus status, int day) {
        return new Object[]{id, 100L, status, ApplicationSource.PLATEFORME, null, LocalDateTime.of(2026, 1, day, 10, 0)};
    }

    /**
     * 4 candidatures : 1 reçue, 1 en cours avec entretien, 1 rejetée après examen, 1 embauchée (sans entretien
     * enregistré). Entonnoir attendu : 4 reçues → 3 examinées → 2 en entretien → 1 embauchée.
     */
    private RecruitmentStats sample() {
        when(jobRepository.findByCompanyId(7L)).thenReturn(List.of(job));
        when(stats.applications(any(), any(), any())).thenReturn(List.of(
                app(1, ApplicationStatus.RECUE, 2),
                app(2, ApplicationStatus.EN_COURS, 2),
                app(3, ApplicationStatus.REJETEE, 5),
                app(4, ApplicationStatus.EMBAUCHEE, 9)));
        when(stats.history(any(), any(), any())).thenReturn(List.<Object[]>of(
                new Object[]{3L, ApplicationStatus.EN_COURS, null}));
        when(stats.interviewed(any(), any(), any())).thenReturn(List.of(2L));
        LocalDateTime applied = LocalDateTime.of(2025, 12, 1, 9, 0);
        when(stats.hires(any(), any(), any())).thenReturn(List.of(
                new Object[]{4L, applied, applied.plusDays(10)},
                new Object[]{6L, applied, applied.plusDays(20)},
                new Object[]{4L, applied, applied.plusDays(30)}));   // deuxième embauche de la même candidature : ignorée
        return service.compute(admin, from, to, null);
    }

    private static void assertStep(ConversionStep step, long count, String rate, String fromPrevious) {
        assertThat(step.count()).isEqualTo(count);
        assertThat(step.rate()).isEqualByComparingTo(rate);
        assertThat(step.fromPrevious()).isEqualByComparingTo(fromPrevious);
    }

    @Test
    @DisplayName("Totaux par statut et offres publiées")
    void totals() {
        RecruitmentStats r = sample();
        assertThat(r.totals().applications()).isEqualTo(4);
        assertThat(r.totals().inProgress()).isEqualTo(2);      // reçue + en cours
        assertThat(r.totals().hired()).isEqualTo(1);
        assertThat(r.totals().rejected()).isEqualTo(1);
        assertThat(r.totals().withdrawn()).isZero();
        assertThat(r.totals().publishedJobs()).isEqualTo(1);
        assertThat(r.byJob()).singleElement().satisfies(j -> {
            assertThat(j.applications()).isEqualTo(4);
            assertThat(j.hired()).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("Entonnoir cumulatif : une étape compte aussi ceux qui sont allés plus loin, taux ≤ 100 %")
    void funnel() {
        List<ConversionStep> c = sample().conversion();
        assertStep(c.get(0), 4, "100.0", "100.0");
        assertStep(c.get(1), 3, "75.0", "75.0");     // le rejeté après examen compte
        assertStep(c.get(2), 2, "50.0", "66.7");     // l'embauché sans entretien enregistré compte
        assertStep(c.get(3), 1, "25.0", "50.0");
        assertThat(c).allSatisfy(s -> assertThat(s.fromPrevious()).isLessThanOrEqualTo(new BigDecimal("100")));
    }

    @Test
    @DisplayName("Délai d'embauche : une seule embauche par candidature, moyenne et médiane")
    void timeToHire() {
        RecruitmentStats.TimeToHire t = sample().timeToHire();
        assertThat(t.hires()).isEqualTo(2);
        assertThat(t.averageDays()).isEqualByComparingTo("15.0");
        assertThat(t.medianDays()).isEqualByComparingTo("15.0");
        assertThat(t.minDays()).isEqualTo(10);
        assertThat(t.maxDays()).isEqualTo(20);
    }

    @Test
    @DisplayName("Courbe : un point par jour sur 10 jours, zéros compris")
    void timeline() {
        List<RecruitmentStats.Bucket> buckets = sample().timeline();
        assertThat(buckets).hasSize(10);
        assertThat(buckets.get(1).applications()).isEqualTo(2);    // 2 janvier
        assertThat(buckets.get(0).applications()).isZero();
        assertThat(buckets.stream().mapToLong(RecruitmentStats.Bucket::applications).sum()).isEqualTo(4);
    }

    @Test
    @DisplayName("Manager non assigné à l'offre : aucune donnée, aucune requête de statistiques")
    void managerOutsideScope() {
        when(jobRepository.findByCompanyId(7L)).thenReturn(List.of(job));
        RecruitmentStats r = service.compute(new Actor(50L, 7L, "MANAGER"), from, to, null);
        assertThat(r.totals().applications()).isZero();
        assertThat(r.conversion()).allSatisfy(s -> assertThat(s.rate()).isNull());
        verifyNoInteractions(stats);
    }

    @Test
    @DisplayName("Période invalide : début après la fin, ou plus de 366 jours")
    void invalidPeriod() {
        assertThatThrownBy(() -> service.compute(admin, to, from, null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.compute(admin, from, from.plusDays(366), null)).isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Granularité : jour jusqu'à 31 jours, semaine jusqu'à 183, mois au-delà")
    void granularity() {
        assertThat(RecruitmentStatsService.granularity(from, from.plusDays(30))).isEqualTo("DAY");
        assertThat(RecruitmentStatsService.granularity(from, from.plusDays(31))).isEqualTo("WEEK");
        assertThat(RecruitmentStatsService.granularity(from, from.plusDays(182))).isEqualTo("WEEK");
        assertThat(RecruitmentStatsService.granularity(from, from.plusDays(183))).isEqualTo("MONTH");
    }

    @Test
    @DisplayName("Tranches : la semaine commence le lundi, le mois le 1er")
    void bucketStart() {
        LocalDate thursday = LocalDate.of(2026, 1, 15);
        assertThat(RecruitmentStatsService.bucketStart(thursday, "WEEK")).isEqualTo(LocalDate.of(2026, 1, 12));
        assertThat(RecruitmentStatsService.bucketStart(thursday, "MONTH")).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(RecruitmentStatsService.bucketStart(thursday, "DAY")).isEqualTo(thursday);
    }
}
