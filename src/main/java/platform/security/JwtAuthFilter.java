package platform.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {

        String header = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (header != null && header.startsWith("Bearer ")
                && SecurityContextHolder.getContext().getAuthentication() == null) {

            String token = header.substring(7);

            if (jwtService.isTokenValid(token)) {
                try {
                    CustomUserDetails details = (CustomUserDetails) userDetailsService.loadUserByUsername(jwtService.extractEmail(token));

                    // Le verrouillage après des mots de passe erronés ne bloque que les nouvelles connexions :
                    // sinon un tiers pourrait couper la session d'un utilisateur connecté en tapant 5 faux mots de passe.
                    if (details.isEnabled() && !issuedBeforePasswordChange(token, details)) {
                        var auth = new UsernamePasswordAuthenticationToken(
                                details, null, details.getAuthorities());
                        auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(auth);
                    }
                } catch (Exception ignored) {
                    // utilisateur supprimé, etc. : on laisse la requête non authentifiée
                }
            }
        }
        chain.doFilter(request, response);
    }

    /** Jeton émis avant le dernier changement de mot de passe : la session correspondante est fermée. */
    private boolean issuedBeforePasswordChange(String token, CustomUserDetails details) {
        LocalDateTime changedAt = details.getUser().getPasswordChangedAt();
        if (changedAt == null) return false;
        java.util.Date issuedAt = jwtService.extractIssuedAt(token);
        return issuedAt == null
                || issuedAt.toInstant().isBefore(changedAt.atZone(ZoneId.systemDefault()).toInstant());
    }
}