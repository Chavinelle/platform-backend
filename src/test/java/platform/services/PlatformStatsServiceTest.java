package platform.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import platform.configs.AppClock;
import platform.dto.response.PlatformStats;
import platform.dto.response.PlatformStats.Bucket;
import platform.dto.response.PlatformStats.SectorCount;
import platform.enums.ApplicationStatus;
import platform.enums.CompanyStatus;
import platform.enums.JobStatus;
import platform.enums.UserStatus;
import platform.exception.BusinessException;
import platform.repositories.PlatformStatsRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Statistiques globales de la plateforme (M11), calculées sur des données aux chiffres connus. */
@ExtendWith(MockitoExtension.class)
class PlatformStatsServiceTest {

    @Mock PlatformStatsRepository stats;

    private PlatformStatsService service;
    private final LocalDate from = LocalDate.of(2026, 1, 1);
    private final LocalDate to = LocalDate.of(2026, 1, 10);

    @BeforeEach
    void setUp() {
        service = new PlatformStatsService(stats, new AppClock("UTC"));
    }

    private static LocalDateTime day(int d) {
        return LocalDateTime.of(2026, 1, d, 10, 0);
    }

    private PlatformStats sample() {
        when(stats.accountsByRoleAndStatus()).thenReturn(List.of(
                new Object[]{"CANDIDAT", UserStatus.ACTIF, true, 35L},
                new Object[]{"CANDIDAT", UserStatus.ACTIF, false, 5L},
                new Object[]{"CANDIDAT", UserStatus.SUSPENDU, true, 2L},
                new Object[]{"RECRUTEUR", UserStatus.ACTIF, true, 6L},
                new Object[]{"ADMIN_ENTREPRISE", UserStatus.ACTIF, true, 3L},
                new Object[]{"MANAGER", UserStatus.SUSPENDU, false, 1L}));
        when(stats.signups(any(), any())).thenReturn(List.of(
                new Object[]{"CANDIDAT", day(2)}, new Object[]{"CANDIDAT", day(2)}, new Object[]{"RECRUTEUR", day(9)}));
        when(stats.applications(any(), any())).thenReturn(List.of(
                new Object[]{ApplicationStatus.RECUE, day(3)},
                new Object[]{ApplicationStatus.EN_COURS, day(3)},
                new Object[]{ApplicationStatus.EMBAUCHEE, day(10)}));
        when(stats.companiesByStatus()).thenReturn(List.of(
                new Object[]{CompanyStatus.VALIDEE, 4L}, new Object[]{CompanyStatus.EN_ATTENTE, 1L}));
        when(stats.newCompanies(any(), any())).thenReturn(1L);
        // 8 offres au statut « publiée », dont une retirée par la modération : 7 seulement sont en ligne.
        when(stats.jobsByStatus()).thenReturn(List.of(
                new Object[]{JobStatus.PUBLIEE, 8L}, new Object[]{JobStatus.BROUILLON, 2L}));
        when(stats.publishedJobs(any(), any())).thenReturn(3L);
        when(stats.onlineBySector(any(), any())).thenReturn(List.of(
                new Object[]{"Santé", 2L}, new Object[]{null, 1L}, new Object[]{"Services numériques", 4L}));
        when(stats.hires(any(), any())).thenReturn(1L);
        when(stats.reportsReceived(any(), any())).thenReturn(3L);
        when(stats.openReports()).thenReturn(2L);
        return service.compute(from, to);
    }

    @Test
    @DisplayName("Comptes : candidats et membres d'entreprise séparés, suspendus et non activés comptés, inscriptions de la période")
    void accounts() {
        PlatformStats s = sample();
        assertThat(s.accounts().total()).isEqualTo(52);
        assertThat(s.accounts().candidates()).isEqualTo(42);
        assertThat(s.accounts().companyMembers()).isEqualTo(10);
        assertThat(s.accounts().suspended()).isEqualTo(3);
        assertThat(s.accounts().notActivated()).isEqualTo(6);
        assertThat(s.accounts().newCandidates()).isEqualTo(2);
        assertThat(s.accounts().newCompanyMembers()).isEqualTo(1);
    }

    @Test
    @DisplayName("Entreprises, offres, candidatures et signalements : statuts absents comptés à zéro")
    void totals() {
        PlatformStats s = sample();
        assertThat(s.companies().total()).isEqualTo(5);
        assertThat(s.companies().validated()).isEqualTo(4);
        assertThat(s.companies().pending()).isEqualTo(1);
        assertThat(s.companies().suspended()).isZero();
        assertThat(s.jobs().published()).isEqualTo(7);
        assertThat(s.jobs().publishedInPeriod()).isEqualTo(3);
        assertThat(s.jobs().byStatus()).hasSize(JobStatus.values().length);
        assertThat(s.applications().received()).isEqualTo(3);
        assertThat(s.applications().hired()).isEqualTo(1);
        assertThat(s.applications().byStatus()).hasSize(ApplicationStatus.values().length)
                .anySatisfy(x -> { assertThat(x.status()).isEqualTo(ApplicationStatus.REJETEE); assertThat(x.count()).isZero(); });
        assertThat(s.reports().received()).isEqualTo(3);
        assertThat(s.reports().open()).isEqualTo(2);
    }

    @Test
    @DisplayName("Chronologie par jour sans trou, secteurs triés du plus fourni au moins fourni")
    void timelineAndSectors() {
        PlatformStats s = sample();
        assertThat(s.period().granularity()).isEqualTo("DAY");
        assertThat(s.timeline()).hasSize(10);
        assertThat(s.timeline().get(1)).isEqualTo(new Bucket(LocalDate.of(2026, 1, 2), 2, 0));
        assertThat(s.timeline().get(2)).isEqualTo(new Bucket(LocalDate.of(2026, 1, 3), 0, 2));
        assertThat(s.timeline().get(8).signups()).isEqualTo(1);
        assertThat(s.timeline().get(9).applications()).isEqualTo(1);
        assertThat(s.publishedBySector()).extracting(SectorCount::sector).containsExactly("Services numériques", "Santé", "");
    }

    @Test
    @DisplayName("Période invalide ou trop longue : refusée avant toute requête")
    void invalidPeriod() {
        assertThatThrownBy(() -> service.compute(to, from)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.compute(LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 10)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("366");
        verifyNoInteractions(stats);
    }
}
