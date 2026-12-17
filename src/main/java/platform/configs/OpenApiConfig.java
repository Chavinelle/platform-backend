package platform.configs;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Documentation de l'API (12.4) : Swagger UI sur {@code /app/swagger-ui.html}, description OpenAPI sur
 * {@code /app/v3/api-docs}. Fermée par défaut en production (profil prod, {@code API_DOCS_ENABLED}).
 * Les endpoints sont regroupés par espace : un menu déroulant de Swagger UI permet de passer de l'un à l'autre.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER = "jeton";

    @Bean
    OpenAPI platformOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title(Branding.NAME + " : API de la plateforme de recrutement")
                        .version("1.0")
                        .description("""
                                API REST de la plateforme de gestion des candidatures (projet de fin d'études, IFRI).

                                **Authentification.** `POST /api/auth/login` renvoie un jeton JWT (`accessToken`). Cliquez sur
                                « Authorize » et collez ce jeton : il est ensuite envoyé dans l'en-tête `Authorization: Bearer …`.
                                Les routes `/api/public/**` (offres, pages entreprises, passage d'un test par lien) n'en ont pas besoin.

                                **Rôles.** `CANDIDAT` → `/api/candidate/**` ; `ADMIN_ENTREPRISE`, `RECRUTEUR`, `MANAGER` → `/api/company/**`
                                (chaque entreprise ne voit que ses données) ; `SUPER_ADMIN` → `/api/admin/**`.

                                **Erreurs.** Corps JSON commun : `status`, `message`, `fieldErrors` (validation). 400 : données invalides ;
                                401 : non connecté ; 403 : action interdite pour ce rôle ; 404 : introuvable ou hors de votre entreprise ;
                                409 : conflit (doublon, modification concurrente) ; 422 : règle métier non respectée ; 429 : trop de tentatives.
                                """)
                        .license(new License().name("Projet académique")))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")
                        .description("Jeton renvoyé par POST /api/auth/login")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }

    // un menu de Swagger UI permet de passer d'un espace à l'autre
    @Bean
    GroupedOpenApi allApi() {
        return group("0-tout", "Toute l'API", "/api/**");
    }

    @Bean
    GroupedOpenApi authApi() {
        return group("1-authentification", "Authentification et invitations", "/api/auth/**");
    }

    @Bean
    GroupedOpenApi publicApi() {
        return group("2-public", "Public (offres, entreprises, tests par lien)", "/api/public/**");
    }

    @Bean
    GroupedOpenApi candidateApi() {
        return group("3-candidat", "Espace candidat", "/api/candidate/**");
    }

    @Bean
    GroupedOpenApi companyApi() {
        return group("4-entreprise", "Espace entreprise (admin, recruteur, manager)", "/api/company/**");
    }

    @Bean
    GroupedOpenApi adminApi() {
        return group("5-administration", "Administration (super administrateur)", "/api/admin/**");
    }

    @Bean
    GroupedOpenApi commonApi() {
        return group("6-commun", "Commun (notifications, compte connecté)", "/api/notifications/**", "/api/me");
    }

    private static GroupedOpenApi group(String name, String description, String... paths) {
        return GroupedOpenApi.builder()
                .group(name)
                .displayName(description)
                .pathsToMatch(paths)
                .build();
    }
}
