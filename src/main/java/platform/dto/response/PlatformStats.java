package platform.dto.response;

import platform.enums.ApplicationStatus;
import platform.enums.JobStatus;

import java.time.LocalDate;
import java.util.List;

/**
 * Statistiques globales de la plateforme, réservées au super administrateur (M11).
 * <ul>
 *   <li>Les « stocks » (comptes, entreprises, offres par statut, signalements à traiter) sont l'état actuel.</li>
 *   <li>Les « flux » (inscriptions, nouvelles entreprises, offres publiées, candidatures, embauches, signalements reçus)
 *       portent sur la période.</li>
 *   <li>Uniquement des nombres agrégés : aucune donnée personnelle, aucune évaluation (RG10).</li>
 * </ul>
 */
public record PlatformStats(
        Period period, Accounts accounts, Companies companies, Jobs jobs, Applications applications,
        Reports reports, List<Bucket> timeline, List<SectorCount> publishedBySector) {

    /** {@code granularity} : DAY, WEEK ou MONTH, choisie selon la durée de la période. */
    public record Period(LocalDate from, LocalDate to, String granularity) {}

    /**
     * Comptes actuels, hors super administrateurs et comptes dont les données ont été effacées.
     * {@code companyMembers} : administrateurs d'entreprise, recruteurs et managers.
     * {@code notActivated} : adresse e-mail jamais confirmée (inscription inachevée, ou candidat ajouté à la main
     * par un recruteur qui n'a pas encore activé son compte).
     */
    public record Accounts(long total, long candidates, long companyMembers, long suspended, long notActivated,
                           long newCandidates, long newCompanyMembers) {}

    public record Companies(long total, long validated, long pending, long refused, long suspended, long newInPeriod) {}

    /** Offres hors modèles ; {@code published} : en ligne en ce moment. */
    public record Jobs(long published, long publishedInPeriod, List<JobStatusCount> byStatus) {}

    public record JobStatusCount(JobStatus status, long count) {}

    /** Candidatures reçues sur la période, par statut actuel ; {@code hired} : embauches prononcées sur la période. */
    public record Applications(long received, long hired, List<StatusCount> byStatus) {}

    public record StatusCount(ApplicationStatus status, long count) {}

    public record Reports(long received, long open) {}

    /** {@code start} : premier jour de la tranche ; inscriptions (candidats et membres d'entreprise) et candidatures. */
    public record Bucket(LocalDate start, long signups, long applications) {}

    /** Offres en ligne par secteur de l'entreprise ({@code sector} vide : secteur non renseigné). */
    public record SectorCount(String sector, long jobs) {}
}
