package ro.utcn.sportbuddy.users.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;
import ro.utcn.sportbuddy.catalog.service.CatalogService;
import ro.utcn.sportbuddy.common.error.ApiException;
import ro.utcn.sportbuddy.common.i18n.RequestLanguage;
import ro.utcn.sportbuddy.common.security.PasswordPolicy;
import ro.utcn.sportbuddy.users.dto.*;
import ro.utcn.sportbuddy.users.model.*;
import ro.utcn.sportbuddy.users.repository.UserRepository;
import ro.utcn.sportbuddy.users.repository.UserSettingsRepository;
import ro.utcn.sportbuddy.users.repository.UserSportRepository;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

@Service
public class UserService {

    private static final ZoneId ZONE = ZoneId.of("Europe/Bucharest");

    private final UserRepository userRepository;
    private final UserSportRepository userSportRepository;
    private final UserSettingsRepository userSettingsRepository;
    private final PasswordEncoder passwordEncoder;
    private final CatalogService catalogService;
    private final AvatarStorage avatarStorage;
    // ObjectProvider: implementarea (din friends) se cere abia la folosire, deci nu apare o dependență circulară
    private final ObjectProvider<FriendshipChecker> friendshipChecker;

    public UserService(UserRepository userRepository, UserSportRepository userSportRepository,
                       UserSettingsRepository userSettingsRepository, PasswordEncoder passwordEncoder,
                       CatalogService catalogService, AvatarStorage avatarStorage,
                       ObjectProvider<FriendshipChecker> friendshipChecker) {
        this.userRepository = userRepository;
        this.userSportRepository = userSportRepository;
        this.userSettingsRepository = userSettingsRepository;
        this.passwordEncoder = passwordEncoder;
        this.catalogService = catalogService;
        this.avatarStorage = avatarStorage;
        this.friendshipChecker = friendshipChecker;
    }

    // ---------- citire ----------

    public List<UserSummary> findAll() {
        return userRepository.findAll().stream().map(UserSummary::from).toList();
    }

    public UserSummary getSummary(Long id) {
        return UserSummary.from(getEntity(id));
    }

    // Pentru alte module (feed, lobbies): datele de afișare ale mai multor utilizatori dintr-o singură interogare.
    public Map<Long, UserRef> findRefs(Collection<Long> ids) {
        Map<Long, UserRef> refs = new HashMap<>();
        if (ids.isEmpty()) return refs;
        for (User u : userRepository.findAllById(ids)) {
            refs.put(u.getId(), new UserRef(u.getId(), u.getUsername(), u.getFullName(), avatarUrl(u)));
        }
        return refs;
    }

    public Optional<Long> findIdByUsername(String username) {
        return userRepository.findByUsernameIgnoreCase(username).map(User::getId);
    }

    public Optional<Long> findIdByEmail(String email) {
        return userRepository.findByEmailIgnoreCase(email).map(User::getId);
    }

    public boolean emailExists(String email) {
        return userRepository.existsByEmailIgnoreCase(email);
    }

    public boolean isActive(Long id) {
        return userRepository.findById(id).map(User::isActive).orElse(false);
    }

    // O sesiune e valabilă cât timp contul e activ și parola nu s-a schimbat de când a fost emis token-ul.
    public boolean isSessionValid(Long id, int tokenVersion) {
        return userRepository.findById(id)
                .filter(User::isActive)
                .map(u -> u.getTokenVersion() == tokenVersion)
                .orElse(false);
    }

    // ---------- pentru autentificare ----------

    // după username sau email
    public Optional<AuthAccount> findAccount(String identifier) {
        return userRepository.findByUsernameIgnoreCase(identifier)
                .or(() -> userRepository.findByEmailIgnoreCase(identifier))
                .filter(User::isActive)
                .map(UserService::toAccount);
    }

    public Optional<AuthAccount> findAccountByEmail(String email) {
        return userRepository.findByEmailIgnoreCase(email).filter(User::isActive).map(UserService::toAccount);
    }

    public Optional<AuthAccount> findAccountByGoogleSubject(String subject) {
        return userRepository.findByGoogleSubject(subject).filter(User::isActive).map(UserService::toAccount);
    }

    public Optional<AuthAccount> findAccount(Long id) {
        return userRepository.findById(id).filter(User::isActive).map(UserService::toAccount);
    }

    @Transactional
    public void markEmailVerified(Long id) {
        getEntity(id).setEmailVerified(true);
    }

    // Prima conectare cu Google a unui cont existent (același email, confirmat de Google).
    // Dacă emailul contului nu fusese confirmat, parola lui nu e de încredere: cine a creat contul
    // poate să nu fie proprietarul emailului. O ștergem; proprietarul își poate seta alta prin resetare.
    @Transactional
    public void linkGoogle(Long id, String subject) {
        User u = getEntity(id);
        if (!u.isEmailVerified()) {
            u.setPasswordHash(null);
            u.bumpTokenVersion();
        }
        u.setGoogleSubject(subject);
        u.setEmailVerified(true);
    }

    // Din linkul primit pe email: emailul e dovedit, iar celelalte sesiuni se închid.
    @Transactional
    public void resetPassword(Long id, String newPassword) {
        PasswordPolicy.check(newPassword, "newPassword");
        User u = getEntity(id);
        u.setPasswordHash(passwordEncoder.encode(newPassword));
        u.setEmailVerified(true);
        u.bumpTokenVersion();
    }

    // ---------- schimbarea emailului (cu confirmare) ----------

    @Transactional
    public void setPendingEmail(Long id, String email) {
        getEntity(id).setPendingEmail(email);
    }

    // Din linkul de confirmare: emailul cerut devine emailul contului. Întoarce noul email.
    @Transactional
    public String applyPendingEmail(Long id) {
        User u = getEntity(id);
        String email = u.getPendingEmail();
        if (email == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_LINK",
                    "Nu există nicio schimbare de email în așteptare.");
        }
        userRepository.findByEmailIgnoreCase(email)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> { throw emailTaken(); });
        u.setEmail(email);
        u.setPendingEmail(null);
        u.setEmailVerified(true);
        return email;
    }

    private static ApiException emailTaken() {
        return new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "Există deja un cont cu acest email.");
    }

    private static AuthAccount toAccount(User u) {
        return new AuthAccount(u.getId(), u.getFullName(), u.getEmail(), u.getPasswordHash(),
                u.isEmailVerified(), u.getGoogleSubject(), u.getTokenVersion());
    }

    @Transactional(readOnly = true)
    public UserMe getMe(Long id) {
        return toMe(getEntity(id));
    }

    // ---------- creare ----------

    @Transactional
    public Long createUser(String fullName, String email, String passwordHash, Integer age,
                           String phone, Long cityId, String bio, AuthProvider provider,
                           List<SportLevelDto> sports) {
        return createUser(fullName, email, passwordHash, age, phone, cityId, bio, provider, sports, true, null);
    }

    // emailVerified = false: contul nu se poate folosi până la confirmarea emailului.
    @Transactional
    public Long createUser(String fullName, String email, String passwordHash, Integer age,
                           String phone, Long cityId, String bio, AuthProvider provider,
                           List<SportLevelDto> sports, boolean emailVerified, String googleSubject) {
        Map<Long, SportLevel> chosenSports = validatedSports(sports);
        User u = new User();
        u.setUsername(generateUsername(fullName, email));
        u.setFullName(fullName);
        u.setEmail(email);
        u.setPasswordHash(passwordHash);
        u.setAuthProvider(provider);
        u.setAge(age);
        u.setPhone(phone);
        u.setCityId(cityId);
        u.setBio(bio);
        u.setEmailVerified(emailVerified);
        u.setGoogleSubject(googleSubject);
        userRepository.save(u);
        chosenSports.forEach((sportId, level) ->
                userSportRepository.save(new UserSport(u.getId(), sportId, level)));
        // contul nou pornește în limba în care s-a înregistrat
        UserSettings settings = new UserSettings(u.getId());
        settings.setLanguage(RequestLanguage.current());
        userSettingsRepository.save(settings);
        return u.getId();
    }

    // ---------- profil ----------

    // Se schimbă doar câmpurile trimise. Telefonul și descrierea se șterg trimițându-le goale.
    @Transactional
    public UserMe updateMe(Long id, UpdateProfileRequest req) {
        User u = getEntity(id);
        if (req.fullName() != null) {
            if (req.fullName().isBlank()) throw invalid("fullName", "Numele nu poate fi gol.");
            u.setFullName(req.fullName().trim());
        }
        // Emailul nu se schimbă de aici: adresa nouă trebuie confirmată (vezi requestEmailChange din auth).
        // Același email trimis din nou (formularul trimite tot) e ignorat.
        if (req.email() != null && !req.email().trim().equalsIgnoreCase(u.getEmail())) {
            throw invalid("email", "Emailul se schimbă din butonul „Schimbă emailul”, cu confirmare.");
        }
        if (req.phone() != null) u.setPhone(blankToNull(req.phone()));
        if (req.age() != null) u.setAge(req.age());
        if (req.cityId() != null) {
            if (catalogService.findCity(req.cityId()).isEmpty()) {
                throw invalid("cityId", "Orașul ales nu există.");
            }
            u.setCityId(req.cityId());
        }
        if (req.description() != null) u.setBio(blankToNull(req.description()));
        return toMe(u);
    }

    // Lista trimisă înlocuiește sporturile: cele lipsă se scot, cele rămase își schimbă nivelul.
    @Transactional
    public UserMe updateSports(Long id, List<SportLevelDto> sports) {
        User u = getEntity(id);
        Map<Long, SportLevel> wanted = validatedSports(sports);
        for (UserSport existing : userSportRepository.findByUserId(id)) {
            SportLevel level = wanted.remove(existing.getSportId());
            if (level == null) userSportRepository.delete(existing);
            else existing.setDeclaredLevel(level);
        }
        wanted.forEach((sportId, level) -> userSportRepository.save(new UserSport(id, sportId, level)));
        return toMe(u);
    }

    // Întoarce noua versiune a sesiunilor: celelalte dispozitive sunt deconectate,
    // iar cel de pe care s-a schimbat parola primește un token nou.
    @Transactional
    public int changePassword(Long id, String currentPassword, String newPassword) {
        User u = getEntity(id);
        if (u.getPasswordHash() == null || !passwordEncoder.matches(currentPassword, u.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WRONG_PASSWORD", "Parola curentă este greșită.");
        }
        PasswordPolicy.check(newPassword, "newPassword");
        if (passwordEncoder.matches(newPassword, u.getPasswordHash())) {
            throw invalid("newPassword", "Parola nouă trebuie să fie diferită de cea curentă.");
        }
        u.setPasswordHash(passwordEncoder.encode(newPassword));
        u.bumpTokenVersion();
        return u.getTokenVersion();
    }

    // Contul devine inactiv și anonimizat. Rândul rămâne, ca lobby-urile și review-urile să nu se strice.
    @Transactional
    public void deleteMe(Long id) {
        User u = getEntity(id);
        u.setActive(false);
        u.setUsername("sters-" + id);
        u.setFullName("Utilizator șters");
        u.setEmail("sters-" + id + "@sters.invalid");
        u.setGoogleSubject(null);
        u.setPendingEmail(null);
        u.bumpTokenVersion();
        u.setPasswordHash(null);
        u.setPhone(null);
        avatarStorage.delete(u.getPhotoPath());
        u.setPhotoPath(null);
        u.setBio(null);
        u.setCityId(null);
        userSportRepository.deleteByUserId(id);
        userSettingsRepository.deleteById(id);
    }

    // ---------- poză de profil ----------

    public static final int MAX_AVATAR_BYTES = 2 * 1024 * 1024;

    // Tipul se află din primii octeți ai fișierului, nu din numele sau Content-Type-ul trimis de browser.
    @Transactional
    public UserMe updateAvatar(Long id, byte[] content) {
        User u = getEntity(id);
        if (content == null || content.length == 0) {
            throw invalid("file", "Alege o imagine.");
        }
        if (content.length > MAX_AVATAR_BYTES) {
            throw invalid("file", "Imaginea poate avea maximum 2 MB.");
        }
        String extension = imageExtension(content)
                .orElseThrow(() -> invalid("file", "Sunt acceptate doar imagini PNG, JPG, WebP sau GIF."));

        String previous = u.getPhotoPath();
        u.setPhotoPath(avatarStorage.save(id, content, extension));
        avatarStorage.delete(previous);
        return toMe(u);
    }

    @Transactional
    public UserMe removeAvatar(Long id) {
        User u = getEntity(id);
        avatarStorage.delete(u.getPhotoPath());
        u.setPhotoPath(null);
        return toMe(u);
    }

    public Optional<AvatarStorage.Avatar> findAvatarFile(String name) {
        return avatarStorage.find(name);
    }

    static Optional<String> imageExtension(byte[] b) {
        if (startsWith(b, 0, 0x89, 'P', 'N', 'G')) return Optional.of("png");
        if (startsWith(b, 0, 0xFF, 0xD8, 0xFF)) return Optional.of("jpg");
        if (startsWith(b, 0, 'G', 'I', 'F', '8')) return Optional.of("gif");
        if (startsWith(b, 0, 'R', 'I', 'F', 'F') && startsWith(b, 8, 'W', 'E', 'B', 'P')) return Optional.of("webp");
        return Optional.empty();
    }

    private static boolean startsWith(byte[] b, int offset, int... expected) {
        if (b.length < offset + expected.length) return false;
        for (int i = 0; i < expected.length; i++) {
            if ((b[offset + i] & 0xFF) != expected[i]) return false;
        }
        return true;
    }

    // Pentru alte module, unde nu e un utilizator anume care se uită (de exemplu topul jucătorilor):
    // profilul cum îl vede un străin. Numele și poza vin mereu; restul doar dacă profilul e public.
    @Transactional
    public PublicProfile getPublicProfile(Long id) {
        return getPublicProfile(null, id);
    }

    // viewerId = cine se uită (null = nimeni anume). Nu e readOnly: settingsOf poate crea setările
    // implicite ale unui utilizator vechi.
    @Transactional
    public PublicProfile getPublicProfile(Long viewerId, Long id) {
        User u = userRepository.findById(id).filter(User::isActive).orElseThrow(this::notFound);
        boolean self = id.equals(viewerId);
        // întâi setarea, ca prietenia să se verifice doar pentru profilurile private
        if (!self && settingsOf(id).getProfileVisibility() == ProfileVisibility.FRIENDS
                && (viewerId == null || !areFriends(viewerId, id))) {
            return new PublicProfile(u.getId(), u.getUsername(), u.getFullName(), avatarUrl(u),
                    null, null, null, List.of(), true);
        }
        return toPublic(u, sportsOf(u.getId()));
    }

    // Pentru listele din alte module (prieteni, sugestii): doar conturile active, fără verificarea vizibilității,
    // pentru că acolo se arată numai nume, oraș și sporturi.
    @Transactional(readOnly = true)
    public Map<Long, PublicProfile> findProfiles(Collection<Long> ids) {
        Map<Long, PublicProfile> profiles = new LinkedHashMap<>();
        if (ids.isEmpty()) return profiles;
        Map<Long, List<SportLevelDto>> sports = new HashMap<>();
        for (UserSport s : userSportRepository.findByUserIdIn(ids)) {
            sports.computeIfAbsent(s.getUserId(), k -> new ArrayList<>())
                    .add(new SportLevelDto(s.getSportId(), s.getDeclaredLevel()));
        }
        for (User u : userRepository.findAllById(ids)) {
            if (u.isActive()) profiles.put(u.getId(), toPublic(u, sports.getOrDefault(u.getId(), List.of())));
        }
        return profiles;
    }

    // Utilizatori activi care joacă măcar un sport comun cu mine; cei din orașul meu primii.
    @Transactional(readOnly = true)
    public List<Long> findSimilarUsers(Long userId) {
        User me = getEntity(userId);
        List<Long> mySports = sportsOf(userId).stream().map(SportLevelDto::sportId).toList();
        if (mySports.isEmpty()) return List.of();
        Set<Long> candidates = new LinkedHashSet<>();
        for (UserSport s : userSportRepository.findBySportIdIn(mySports)) {
            if (!s.getUserId().equals(userId)) candidates.add(s.getUserId());
        }
        List<User> users = userRepository.findAllById(candidates).stream().filter(User::isActive).toList();
        return users.stream()
                .sorted(Comparator.comparing((User u) -> !Objects.equals(u.getCityId(), me.getCityId()))
                        .thenComparing(User::getId))
                .map(User::getId)
                .toList();
    }

    @Transactional
    public WhoCanAddMe whoCanAddMe(Long userId) {
        return settingsOf(userId).getWhoCanAddMe();
    }

    private boolean areFriends(Long a, Long b) {
        FriendshipChecker checker = friendshipChecker.getIfAvailable();
        return checker != null && checker.areFriends(a, b);
    }

    private PublicProfile toPublic(User u, List<SportLevelDto> sports) {
        return new PublicProfile(u.getId(), u.getUsername(), u.getFullName(), avatarUrl(u), u.getCityId(),
                u.getBio(), u.getCreatedAt().atZone(ZONE).toLocalDate(), sports, false);
    }

    // ---------- setări ----------

    @Transactional
    public UserSettingsDto getSettings(Long userId) {
        return toDto(settingsOf(userId));
    }

    @Transactional
    public UserSettingsDto updateSettings(Long userId, UserSettingsDto dto) {
        UserSettings s = settingsOf(userId);
        s.setTheme(dto.theme());
        s.setShowWeather(dto.showWeather());
        s.setNotifJoinRequests(dto.notifyJoinRequests());
        s.setNotifMessages(dto.notifyMessages());
        s.setNotifReminders(dto.notifyReminder());
        s.setNotifEmailDigest(dto.notifyWeeklyDigest());
        s.setProfileVisibility(dto.profileVisibility());
        s.setWhoCanAddMe(dto.whoCanAddMe());
        s.setShowFriendList(dto.showFriendsList());
        if (dto.language() != null) s.setLanguage(dto.language());
        if (dto.currency() != null) s.setCurrency(dto.currency());
        return toDto(s);
    }

    // ---------- helperi ----------

    private User getEntity(Long id) {
        return userRepository.findById(id).orElseThrow(this::notFound);
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Utilizatorul nu există.");
    }

    private static ApiException invalid(String field, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Date invalide.",
                Map.of(field, message));
    }

    private static String blankToNull(String s) {
        return s.isBlank() ? null : s.trim();
    }

    // Cel puțin un sport, fără dubluri, toate existente în catalog.
    private Map<Long, SportLevel> validatedSports(List<SportLevelDto> sports) {
        if (sports == null || sports.isEmpty()) {
            throw invalid("sports", "Alege cel puțin un sport.");
        }
        Map<Long, SportLevel> unique = new LinkedHashMap<>();
        for (SportLevelDto s : sports) {
            if (s == null || s.sportId() == null || s.level() == null) {
                throw invalid("sports", "Sporturile selectate sunt invalide.");
            }
            unique.put(s.sportId(), s.level());
        }
        for (Long sportId : unique.keySet()) {
            if (catalogService.findSport(sportId).isEmpty()) {
                throw invalid("sports", "Sportul ales nu există.");
            }
        }
        return unique;
    }

    private UserSettings settingsOf(Long userId) {
        return userSettingsRepository.findById(userId)
                .orElseGet(() -> userSettingsRepository.save(new UserSettings(getEntity(userId).getId())));
    }

    private static UserSettingsDto toDto(UserSettings s) {
        return new UserSettingsDto(s.getTheme(), s.isShowWeather(), s.isNotifJoinRequests(),
                s.isNotifMessages(), s.isNotifReminders(), s.isNotifEmailDigest(),
                s.getProfileVisibility(), s.getWhoCanAddMe(), s.isShowFriendList(),
                s.getLanguage(), s.getCurrency());
    }

    private List<SportLevelDto> sportsOf(Long userId) {
        return userSportRepository.findByUserId(userId).stream()
                .map(s -> new SportLevelDto(s.getSportId(), s.getDeclaredLevel())).toList();
    }

    public UserMe toMe(User u) {
        List<SportLevelDto> sports = sportsOf(u.getId());
        return new UserMe(u.getId(), u.getUsername(), u.getFullName(), u.getEmail(), u.getPhone(),
                u.getAge(), avatarUrl(u), u.getCityId(), u.getBio(),
                LocalDateTime.ofInstant(u.getCreatedAt(), ZONE), sports, completion(u, sports),
                u.getPasswordHash() != null, u.getPendingEmail());
    }

    private static String avatarUrl(User u) {
        return u.getPhotoPath() == null ? null : "/api/uploads/" + u.getPhotoPath();
    }

    private static boolean has(String s) {
        return s != null && !s.isBlank();
    }

    // 4 câmpuri obligatorii x 10% + 4 opționale x 15% = 100%
    private static ProfileCompletion completion(User u, List<SportLevelDto> sports) {
        int percent = 0;
        if (has(u.getFullName())) percent += 10;
        if (has(u.getEmail())) percent += 10;
        if (u.getAge() != null) percent += 10;
        if (!sports.isEmpty()) percent += 10;

        List<String> missing = new ArrayList<>();
        if (has(u.getPhone())) percent += 15; else missing.add("phone");
        if (has(u.getPhotoPath())) percent += 15; else missing.add("avatar");
        if (u.getCityId() != null) percent += 15; else missing.add("city");
        if (has(u.getBio())) percent += 15; else missing.add("description");
        return new ProfileCompletion(percent, missing);
    }

    private String generateUsername(String fullName, String email) {
        String base = slug(fullName);
        if (base.isEmpty()) base = slug(email.substring(0, email.indexOf('@')));
        if (base.isEmpty()) base = "user";
        String candidate = base;
        int n = 1;
        while (userRepository.existsByUsernameIgnoreCase(candidate)) {
            n++;
            candidate = base + n;
        }
        return candidate;
    }

    private static String slug(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase();
        return n.replaceAll("[^a-z0-9]+", ".").replaceAll("^\\.+|\\.+$", "");
    }
}