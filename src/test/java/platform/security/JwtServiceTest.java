package platform.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import platform.entities.Role;
import platform.entities.User;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Jetons d'authentification : secret obligatoire, signature et expiration vérifiées. */
class JwtServiceTest {

    private static final String SECRET = "secret-de-test-unitaire-de-32-octets-au-moins!";

    private static User user() {
        Role role = new Role();
        role.setName("RECRUTEUR");
        User u = new User();
        u.setId(42L);
        u.setEmail("awa@exemple.test");
        u.setRole(role);
        return u;
    }

    @Test
    @DisplayName("Secret absent ou de moins de 32 octets → refus au démarrage")
    void rejectsWeakSecret() {
        assertThatThrownBy(() -> new JwtService(null, 15)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService("trop-court", 15)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService("x".repeat(31), 15)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("Jeton émis : valide, porte l'e-mail de l'utilisateur, durée en millisecondes")
    void roundTrip() {
        JwtService jwt = new JwtService(SECRET, 15);
        String token = jwt.generateToken(user());
        assertThat(jwt.isTokenValid(token)).isTrue();
        assertThat(jwt.extractEmail(token)).isEqualTo("awa@exemple.test");
        assertThat(jwt.getExpirationMs()).isEqualTo(15 * 60_000L);
    }

    @Test
    @DisplayName("Jeton modifié (contenu ou signature) → invalide")
    void tamperedToken() {
        JwtService jwt = new JwtService(SECRET, 15);
        String[] parts = jwt.generateToken(user()).split("\\.");
        String otherPayload = new JwtService(SECRET, 15).generateToken(otherUser()).split("\\.")[1];
        assertThat(jwt.isTokenValid(parts[0] + "." + otherPayload + "." + parts[2])).isFalse();
        // on modifie le PREMIER caractère : le dernier ne porte que 4 bits utiles (2 bits de bourrage en base64url),
        // si bien que passer de « A » à « B » pouvait laisser la signature décodée identique (échec aléatoire 1 fois sur 16)
        char first = parts[2].charAt(0);
        String badSignature = (first == 'A' ? 'B' : 'A') + parts[2].substring(1);
        assertThat(jwt.isTokenValid(parts[0] + "." + parts[1] + "." + badSignature)).isFalse();
    }

    @Test
    @DisplayName("Jeton signé avec un autre secret → invalide")
    void otherSecret() {
        String token = new JwtService("un-autre-secret-tout-aussi-long-que-le-premier", 15).generateToken(user());
        assertThat(new JwtService(SECRET, 15).isTokenValid(token)).isFalse();
    }

    @Test
    @DisplayName("Jeton expiré → invalide")
    void expiredToken() {
        String token = new JwtService(SECRET, -1).generateToken(user());
        assertThat(new JwtService(SECRET, 15).isTokenValid(token)).isFalse();
    }

    @Test
    @DisplayName("Valeurs quelconques (vide, texte, null) → invalides, sans exception")
    void garbage() {
        JwtService jwt = new JwtService(SECRET, 15);
        assertThat(jwt.isTokenValid("")).isFalse();
        assertThat(jwt.isTokenValid("abc.def.ghi")).isFalse();
        assertThat(jwt.isTokenValid(null)).isFalse();
    }

    private static User otherUser() {
        User u = user();
        u.setId(1L);
        u.setEmail("admin@exemple.test");
        return u;
    }
}
