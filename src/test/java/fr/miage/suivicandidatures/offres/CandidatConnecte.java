package fr.miage.suivicandidatures.offres;

import fr.miage.suivicandidatures.commun.CandidatCourant;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithSecurityContext;
import org.springframework.security.test.context.support.WithSecurityContextFactory;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;

/**
 * Pour les tests : simule un candidat connecté avec cet identifiant, comme le fait la connexion de Kyrylo
 * ({@link CandidatCourant} lit l'identifiant du candidat dans la session).
 * Contrairement à @WithMockUser, le code qui appelle {@code CandidatCourant.id()} fonctionne.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
@WithSecurityContext(factory = CandidatConnecte.Fabrique.class)
public @interface CandidatConnecte {

    long value();

    class Fabrique implements WithSecurityContextFactory<CandidatConnecte> {

        @Override
        public SecurityContext createSecurityContext(CandidatConnecte annotation) {
            long id = annotation.value();
            CandidatCourant.Identite identite = () -> id;
            SecurityContext contexte = SecurityContextHolder.createEmptyContext();
            contexte.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    identite, null, List.of(new SimpleGrantedAuthority("ROLE_CANDIDAT"))));
            return contexte;
        }
    }
}
