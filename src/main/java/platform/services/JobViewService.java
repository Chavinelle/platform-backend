package platform.services;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import platform.repositories.JobRepository;
import platform.security.CustomUserDetails;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class JobViewService {

    private static final Pattern BOT =
            Pattern.compile("bot|crawl|spider|slurp|preview|facebookexternalhit", Pattern.CASE_INSENSITIVE);

    private final JobRepository jobRepository;
    private final ViewDeduplicator deduplicator;

    @Transactional
    public void record(Long jobId, Long jobCompanyId, CustomUserDetails viewer, HttpServletRequest request) {
        // un membre de l'entreprise qui prévisualise sa propre offre ne compte pas
        if (viewer != null && jobCompanyId.equals(viewer.getCompanyId())) return;

        String userAgent = request.getHeader("User-Agent");
        if (userAgent == null || BOT.matcher(userAgent).find()) return;

        String visitor = viewer != null
                ? "u" + viewer.getId()
                : "a" + sha256(request.getRemoteAddr() + "|" + userAgent);

        if (deduplicator.firstView(jobId + ":" + visitor, Instant.now())) {
            jobRepository.incrementViews(jobId);
        }
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}