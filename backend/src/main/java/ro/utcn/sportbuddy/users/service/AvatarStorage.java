package ro.utcn.sportbuddy.users.service;

import org.springframework.stereotype.Component;
import ro.utcn.sportbuddy.users.model.UserAvatar;
import ro.utcn.sportbuddy.users.repository.UserAvatarRepository;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

// Pozele de profil se salvează în baza de date (tabelul user_avatars). În users.photo_path rămâne doar numele.
@Component
public class AvatarStorage {

    // Doar nume generate de noi: <userId>-<uuid>.<extensie>. Orice altceva (de exemplu "../") este refuzat.
    private static final Pattern FILE_NAME = Pattern.compile("^\\d+-[0-9a-f]{32}\\.(png|jpg|webp|gif)$");

    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "png", "image/png", "jpg", "image/jpeg", "webp", "image/webp", "gif", "image/gif");

    public record Avatar(String contentType, byte[] data) {}

    private final UserAvatarRepository repository;

    public AvatarStorage(UserAvatarRepository repository) {
        this.repository = repository;
    }

    public String save(Long userId, byte[] content, String extension) {
        String type = CONTENT_TYPES.get(extension);
        if (type == null) {
            throw new IllegalArgumentException("Extensie necunoscută: " + extension);
        }
        String name = userId + "-" + UUID.randomUUID().toString().replace("-", "") + "." + extension;
        repository.save(new UserAvatar(name, type, content));
        return name;
    }

    public void delete(String name) {
        if (name == null || !FILE_NAME.matcher(name).matches()) return;
        repository.deleteById(name);
    }

    public Optional<Avatar> find(String name) {
        if (name == null || !FILE_NAME.matcher(name).matches()) return Optional.empty();
        return repository.findById(name).map(a -> new Avatar(a.getContentType(), a.getData()));
    }
}
