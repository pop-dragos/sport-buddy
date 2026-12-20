package ro.utcn.sportbuddy.common.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

// Oprește pornirea în producție dacă setările ar lăsa aplicația deschisă:
// - profilul dev împreună cu prod (antetul X-Dev-User ar permite intrarea în orice cont fără parolă);
// - secretul JWT din repo sau prea scurt (tokenurile ar putea fi falsificate de oricine citește codul).
@Component
public class StartupGuard {

    static final int MIN_SECRET_LENGTH = 32;

    public StartupGuard(Environment env, @Value("${app.jwt.secret}") String jwtSecret) {
        check(env.acceptsProfiles(Profiles.of("prod")), env.acceptsProfiles(Profiles.of("dev")), jwtSecret);
    }

    static void check(boolean prod, boolean dev, String jwtSecret) {
        if (!prod) return;
        if (dev) {
            throw new IllegalStateException(
                    "Profilul dev nu poate fi activ în producție (X-Dev-User ar ocoli autentificarea). "
                            + "Setează SPRING_PROFILES_ACTIVE=prod.");
        }
        if (jwtSecret == null || jwtSecret.length() < MIN_SECRET_LENGTH || isPlaceholder(jwtSecret)) {
            throw new IllegalStateException(
                    "APP_JWT_SECRET lipsește, e prea scurt (minim " + MIN_SECRET_LENGTH
                            + " de caractere) sau e secretul de exemplu din repo. Setează un secret propriu.");
        }
    }

    // secretele de exemplu din application.properties, .env.example și application-local.properties.example
    private static boolean isPlaceholder(String secret) {
        String s = secret.toLowerCase();
        return s.contains("dev-secret") || s.contains("schimba");
    }
}
