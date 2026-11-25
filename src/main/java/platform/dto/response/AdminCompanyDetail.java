package platform.dto.response;

import platform.enums.UserStatus;

import java.util.List;

/** Fiche d'une entreprise pour le super administrateur, avec ses membres. */
public record AdminCompanyDetail(AdminCompanyItem company, String website, String size, String description,
                                 List<Member> members) {

    public record Member(Long id, String name, String email, String role, UserStatus status, boolean emailVerified) {}
}
